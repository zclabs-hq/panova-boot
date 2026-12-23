/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev). All rights reserved.
 *
 * This file is part of Panova and is licensed under the Panova Source License, Version 1.0.
 * Free for personal, non-commercial study and internal, non-production evaluation only.
 * Commercial use, production deployment, and customer delivery require prior authorization.
 *
 * Provided "AS IS", without warranty of any kind.
 * See the LICENSE file in the repository root for full terms and authorization requests.
 */

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileUploadRulesDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.ContentDisposition;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.regex.Pattern;

/**
 * 把上传内容写入临时文件，检查大小和类型后保存到存储；文件记录由调用方登记
 * <p>
 * 扩展名白名单、大小上限和目录前缀由调用方按业务规则传入，本类不读取任何业务配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
@Slf4j
public final class FileObjectWriter {

    /**
     * 复制上传内容时的缓冲区大小
     */
    private static final int COPY_BUFFER_BYTES = 64 * 1024;

    /**
     * 对象键重名时换随机码重试的最多次数
     */
    private static final int MAX_WRITE_ATTEMPTS = 3;

    /**
     * 随机码取 UUID 的前 8 位，用于区分同名上传
     */
    private static final int RANDOM_SUFFIX_LENGTH = 8;

    /**
     * 文件名主体的 UTF-8 字节上限，给时间、单号、随机码和扩展名留出空间
     */
    private static final int MAX_NAME_PART_BYTES = 96;

    /**
     * 业务单号的 UTF-8 字节上限，截短时保留完整字符
     */
    private static final int MAX_BUSINESS_NO_BYTES = 64;

    /**
     * 文件名中需要替换为下划线的字符：路径分隔符、控制字符和各平台的禁用字符
     */
    private static final Pattern UNSAFE_FILENAME_CHARACTERS = Pattern.compile("[\\\\/:*?\"<>|\\p{Cc}]");

    private FileObjectWriter() {
    }

    /**
     * 将内容流写入临时文件，按实际大小和文件头校验后保存到存储
     * <p>
     * 对象键为 {@code 目录前缀/yyyy/MM/dd/时间_单号_原名_随机码.扩展名}
     *
     * @param storage   已选定的上传存储
     * @param directory 目录前缀，不带首尾斜杠，由调用方按租户等业务范围划分
     * @param source    原始名称、可选业务单号和内容流
     * @param rules     生效的上传规则，限制扩展名和大小
     * @return {@link StoredFileObjectDTO} 已成功写入的原件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static StoredFileObjectDTO write(FileStorage storage, String directory, UploadSource source,
                                            FileUploadRulesDTO rules) {
        // 1. 校验文件名，按扩展名白名单拒绝不允许的类型
        String checkedName = FileContentValidator.name(source.name());
        String extension = allowedExtension(checkedName, rules);
        Path temporary = null;
        try {
            // 2. 先写入临时文件，实际大小超限时立即拒绝，再用文件头核对类型
            temporary = Files.createTempFile("panova-file-", ".tmp");
            CopiedOriginal copied = copyOriginal(source.input(), temporary, rules.maxSizeBytes());
            String mime = FileContentValidator.mime(copied.header(), extension);
            FileObjectMetadataDTO metadata = new FileObjectMetadataDTO(copied.size(), mime, downloadDisposition(checkedName));

            // 3. 目录和文件名使用同一个时间点，避免跨零点时两者日期不一致
            LocalDateTime uploadedAt = LocalDateTime.now(TimeZones.DEFAULT_ZONE);
            String keyDirectory = keyDirectory(directory, uploadedAt);

            // 4. 写入存储；对象键重名时换随机码重试，其他失败删除可能残留的半成品
            for (int attempt = 1; ; attempt++) {
                String filename = createFilename(checkedName, extension, source.businessNo(), uploadedAt);
                String key = storage.createKey(String.join(Chars.SLASH, keyDirectory, filename));
                try (InputStream original = Files.newInputStream(temporary)) {
                    storage.write(key, original, metadata);
                } catch (FileAlreadyExistsException ex) {
                    // 重名的对象属于其他上传，不能删除，只换随机码重试
                    if (attempt >= MAX_WRITE_ATTEMPTS) {
                        throw ex;
                    }
                    continue;
                } catch (IOException | RuntimeException ex) {
                    try {
                        storage.delete(key);
                    } catch (IOException | RuntimeException cleanup) {
                        ex.addSuppressed(cleanup);
                        log.error("未完成上传清理失败, storageCode={}, objectKey={}", storage.code(), key, cleanup);
                    }
                    throw ex;
                }
                return StoredFileObjectDTO.builder()
                    .storageCode(storage.code())
                    .objectKey(key)
                    .originalName(checkedName)
                    .extension(extension)
                    .mimeType(mime)
                    .size(metadata.size())
                    .build();
            }
        } catch (IOException ex) {
            log.error("原件上传失败, storageCode={}", storage.code(), ex);
            throw BizException.i18n("file.storage.failed");
        } finally {
            removeTemporary(temporary);
        }
    }

    /**
     * 提取扩展名并按白名单检查，文件名须已通过 {@link FileContentValidator#name(String)}
     *
     * @param checkedName 已校验的原始文件名
     * @param rules       生效的上传规则
     * @return {@link String} 允许上传的小写扩展名，无扩展名时为空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static String allowedExtension(String checkedName, FileUploadRulesDTO rules) {
        String extension = FileContentValidator.extension(checkedName);
        if (!rules.allows(extension)) {
            throw BizException.i18n("file.type.not-allowed", StringUtils.defaultIfEmpty(extension, checkedName));
        }
        return extension;
    }

    /**
     * 为浏览器直传生成新对象键，规则同 {@link #write}；对象由浏览器写入，键已存在时存储按条件写入拒绝
     *
     * @param storage    已选定的上传存储
     * @param directory  目录前缀，不带首尾斜杠
     * @param upload     已通过检查的文件名和扩展名
     * @param businessNo 可选业务单号
     * @return {@link String} 已加配置前缀的完整对象键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static String newKey(FileStorage storage, String directory, CheckedUpload upload, String businessNo) {
        LocalDateTime uploadedAt = LocalDateTime.now(TimeZones.DEFAULT_ZONE);
        return storage.createKey(String.join(Chars.SLASH, keyDirectory(directory, uploadedAt),
            createFilename(upload.name(), upload.extension(), businessNo, uploadedAt)));
    }

    /**
     * 对象键的目录部分：目录前缀/yyyy/MM/dd
     *
     * @param directory  目录前缀，不带首尾斜杠
     * @param uploadedAt 本次上传统一使用的上海时间
     * @return {@link String} 不带首尾斜杠的目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static String keyDirectory(String directory, LocalDateTime uploadedAt) {
        String datePath = uploadedAt.format(DateTimeUtils.DEFAULT_DATE_FORMATTER).replace(Chars.PLACEHOLDER, Chars.SLASH);
        return String.join(Chars.SLASH, directory, datePath);
    }

    /**
     * 以原文件名下载的 Content-Disposition，写入时保存在对象上，分享链接也据此按原名下载
     *
     * @param name 原始文件名
     * @return {@link String} attachment 形式的响应头值，非 ASCII 文件名按 RFC 5987 编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static String downloadDisposition(String name) {
        return ContentDisposition.attachment().filename(name, StandardCharsets.UTF_8).build().toString();
    }

    /**
     * 生成对象文件名：时间_单号_原名_随机码.扩展名，没有单号时省略该段
     *
     * @param name       已校验的原始文件名
     * @param extension  已通过白名单的小写扩展名，设置项限定为小写字母和数字，无需再替换字符
     * @param businessNo 可选业务单号
     * @param uploadedAt 本次上传统一使用的上海时间
     * @return {@link String} 可用于本地或对象存储的单段文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static String createFilename(String name, String extension, String businessNo, LocalDateTime uploadedAt) {
        int dot = name.lastIndexOf(Chars.DOT);
        String baseName = dot < 0 ? name : name.substring(0, dot);
        String namePart = StringUtils.defaultIfBlank(safeFilenamePart(baseName, MAX_NAME_PART_BYTES), "file");
        String businessPart = safeFilenamePart(businessNo, MAX_BUSINESS_NO_BYTES);
        String label = businessPart.isEmpty() ? namePart : String.join(Chars.UNDERSCORE, businessPart, namePart);
        String random = UuidUtils.uuid().substring(0, RANDOM_SUFFIX_LENGTH);
        String filename = "%s_%s_%s".formatted(uploadedAt.format(DateTimeUtils.COMPACT_DATE_TIME_MS_FORMATTER), label, random);
        return extension.isEmpty() ? filename : "%s.%s".formatted(filename, extension);
    }

    /**
     * 替换文件名中的不安全字符，并按 UTF-8 字节数截短；只影响对象键，文件记录保留原值
     *
     * @param value    原始名称片段，可为空
     * @param maxBytes 该片段的最大 UTF-8 字节数
     * @return {@link String} 不含路径分隔符或控制字符的名称片段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static String safeFilenamePart(String value, int maxBytes) {
        String cleaned = UNSAFE_FILENAME_CHARACTERS.matcher(StringUtils.defaultString(value))
            .replaceAll(Chars.UNDERSCORE).strip();
        return Utf8Utils.truncate(cleaned, maxBytes);
    }

    /**
     * 复制内容到临时文件，同时累计大小并保留文件头；超出大小上限立即停止
     *
     * @param input        原件流
     * @param temporary    本次临时文件
     * @param maxSizeBytes 本次允许的最大字节数
     * @return {@link CopiedOriginal} 实际大小和用于类型识别的文件头
     * @throws IOException 内容读取或临时文件写入失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static CopiedOriginal copyOriginal(InputStream input, Path temporary, long maxSizeBytes) throws IOException {
        long received = 0;
        byte[] header = new byte[FileContentValidator.HEADER_BYTES];
        int headerLength = 0;
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        try (OutputStream output = Files.newOutputStream(temporary)) {
            int length;
            while ((length = input.read(buffer)) != -1) {
                // 按实际读到的字节数判断大小，不信任客户端声明的长度
                received += length;
                if (received > maxSizeBytes) {
                    throw BizException.i18n("file.size.invalid");
                }
                // 只保留前 HEADER_BYTES 个字节用于类型识别，避免再读一次临时文件
                int headerPart = Math.min(length, header.length - headerLength);
                if (headerPart > 0) {
                    System.arraycopy(buffer, 0, header, headerLength, headerPart);
                    headerLength += headerPart;
                }
                output.write(buffer, 0, length);
            }
        }
        return new CopiedOriginal(received, Arrays.copyOf(header, headerLength));
    }

    /**
     * 待写入的原件，名称和单号用于生成对象键
     *
     * @param name       原始名称，写入前校验
     * @param businessNo 可选业务单号，未填写时省略文件名中的该段
     * @param input      调用方负责关闭的输入流
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public record UploadSource(String name, String businessNo, InputStream input) {
    }

    /**
     * 临时文件的复制结果
     *
     * @param size   实际字节数
     * @param header 文件开头最多 {@link FileContentValidator#HEADER_BYTES} 个字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private record CopiedOriginal(long size, byte[] header) {
    }

    /**
     * 删除临时文件；失败时只记录日志，不掩盖本次上传的结果或异常
     *
     * @param temporary 本次临时文件，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static void removeTemporary(Path temporary) {
        if (temporary == null) {
            return;
        }
        try {
            Files.deleteIfExists(temporary);
        } catch (IOException ex) {
            log.error("上传临时文件清理失败, path={}", temporary, ex);
        }
    }
}
