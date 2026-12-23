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
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.web.FileRangeException;
import cn.zclabs.panova.modules.system.api.enums.FileType;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.setting.FileUploadSetting;
import cn.zclabs.panova.plugins.file.storage.api.FileStorage;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileObjectMetadataDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileShareLinkDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.FileUploadRulesDTO;
import cn.zclabs.panova.plugins.file.storage.api.dto.StoredFileObjectDTO;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpRange;
import org.springframework.stereotype.Component;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.NoSuchFileException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;

/**
 * 将文件配置和租户范围转换为存储参数，处理原件及缩略图
 * 权限校验和文件记录写入由调用方负责
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Slf4j
@Component
public class FileObjectStorage {

    /**
     * 缩略图统一放在各存储的 thumb 目录下
     */
    private static final String THUMBNAIL_DIRECTORY = "thumb";

    /**
     * 缩略图文件扩展名，与生成格式一致
     */
    private static final String THUMBNAIL_EXTENSION = ".jpg";

    /**
     * 缩略图生成队列的最长等待时间，超时后本次不生成
     */
    private static final long THUMBNAIL_WAIT_SECONDS = 30;

    /**
     * 按存储标识取得实例
     */
    private final FileStorageRegistry fileStorageRegistry;

    /**
     * 文件配置，提供缩略图尺寸、原图大小和生成并发数限制
     */
    private final FileProperties fileProperties;

    /**
     * 限制同时解码原图的任务数
     */
    private final Semaphore thumbnailPermits;

    /**
     * 按配置限制同时生成缩略图的任务数
     *
     * @param fileStorageRegistry 存储实例注册表
     * @param fileProperties      文件配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileObjectStorage(FileStorageRegistry fileStorageRegistry, FileProperties fileProperties) {
        this.fileStorageRegistry = fileStorageRegistry;
        this.fileProperties = fileProperties;
        this.thumbnailPermits = new Semaphore(fileProperties.getThumbnail().getConcurrency());
    }

    /**
     * 按系统设置的上传规则写入原件，目录按平台或租户划分
     *
     * @param storage  已选定的上传存储，由文件用例按租户配置选择
     * @param setting  当前工作区生效的上传设置
     * @param tenantId 当前租户，平台为 null
     * @param source   原始名称、可选业务单号和内容流
     * @return {@link StoredFileObjectDTO} 已成功写入的原件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public StoredFileObjectDTO store(FileStorage storage, FileUploadSetting setting, Long tenantId,
                                     FileObjectWriter.UploadSource source) {
        FileUploadRulesDTO rules = new FileUploadRulesDTO(Set.copyOf(setting.allowedExtensions()), setting.maxSizeBytes());
        return storeGenerated(storage, rules, tenantId, source);
    }

    /**
     * 按指定规则写入原件，供系统生成的文件使用，目录同上传
     *
     * @param storage  已选定的上传存储
     * @param rules    本次写入的扩展名和大小规则
     * @param tenantId 当前租户，平台为 null
     * @param source   原始名称、可选业务单号和内容流
     * @return {@link StoredFileObjectDTO} 已成功写入的原件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public StoredFileObjectDTO storeGenerated(FileStorage storage, FileUploadRulesDTO rules, Long tenantId,
                                              FileObjectWriter.UploadSource source) {
        return FileObjectWriter.write(storage, scopeDirectory(tenantId), source, rules);
    }

    /**
     * 按上传设置检查一个待上传文件的名称、扩展名和声明大小，不读取内容
     *
     * @param setting 当前工作区生效的上传设置
     * @param name    原始文件名
     * @param size    声明的字节数
     * @return {@link CheckedUpload} 通过检查的文件
     * @throws BizException 文件名、扩展名或大小不符合上传规则时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public CheckedUpload checkUpload(FileUploadSetting setting, String name, long size) {
        FileUploadRulesDTO rules = new FileUploadRulesDTO(Set.copyOf(setting.allowedExtensions()), setting.maxSizeBytes());
        String checkedName = FileContentValidator.name(name);
        String extension = FileObjectWriter.allowedExtension(checkedName, rules);
        if (size < 0 || size > rules.maxSizeBytes()) {
            throw BizException.i18n("file.size.invalid");
        }
        return new CheckedUpload(checkedName, extension, FileContentValidator.expectedMime(extension), size);
    }

    /**
     * 为浏览器直传生成对象键和预签名 PUT 请求，目录与后端接收的上传一致
     *
     * @param storage    已开启直传的上传存储
     * @param tenantId   当前租户，平台为 null
     * @param upload     通过检查的文件
     * @param businessNo 可选业务单号，用于对象文件名
     * @param duration   预签名地址有效期
     * @return {@link PresignedUpload} 对象键和预签名请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public PresignedUpload presignPut(FileStorage storage, Long tenantId, CheckedUpload upload, String businessNo,
                                      Duration duration) {
        String key = FileObjectWriter.newKey(storage, scopeDirectory(tenantId), upload, businessNo);
        try {
            FileObjectMetadataDTO metadata = new FileObjectMetadataDTO(upload.size(), upload.mimeType(),
                FileObjectWriter.downloadDisposition(upload.name()));
            return new PresignedUpload(key, storage.presignPut(key, metadata, duration));
        } catch (IOException | RuntimeException ex) {
            log.error("直传地址生成失败, storageCode={}", storage.code(), ex);
            throw BizException.i18n("file.storage.failed");
        }
    }

    /**
     * 核对浏览器直传的对象：长度与声明一致，前 8 KiB 的文件头与扩展名相符
     *
     * @param storageCode 对象所在存储
     * @param objectKey   准备阶段生成的对象键
     * @param upload      准备阶段通过检查的文件
     * @return {@link StoredFileObjectDTO} 可以登记的原件
     * @throws BizException 对象不存在、长度不符或文件头与扩展名不符时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    public StoredFileObjectDTO verifyUploaded(String storageCode, String objectKey, CheckedUpload upload) {
        FileStorage storage = fileStorageRegistry.get(storageCode);
        try {
            // 1. 对象必须存在，长度与签名时声明的一致
            FileObjectMetadataDTO metadata = storage.head(objectKey)
                .orElseThrow(() -> BizException.i18n("file.upload.not-received"));
            if (metadata.size() != upload.size()) {
                throw BizException.i18n("file.size.invalid");
            }

            // 2. 读取文件头核对类型，空文件没有可读内容
            byte[] header = new byte[0];
            if (upload.size() > 0) {
                try (InputStream input = storage.read(objectKey, 0,
                    Math.min(upload.size(), FileContentValidator.HEADER_BYTES))) {
                    header = input.readAllBytes();
                }
            }
            FileContentValidator.mime(header, upload.extension());
            return StoredFileObjectDTO.builder()
                .storageCode(storageCode)
                .objectKey(objectKey)
                .originalName(upload.name())
                .extension(upload.extension())
                .mimeType(upload.mimeType())
                .size(upload.size())
                .build();
        } catch (NoSuchFileException ex) {
            throw BizException.i18n("file.upload.not-received");
        } catch (IOException ex) {
            log.error("直传对象核对失败, storageCode={}", storageCode, ex);
            throw BizException.i18n("file.storage.failed");
        }
    }

    /**
     * 打开原文件，可通过 Range 请求头指定一段字节范围；文件大小以数据库记录为准
     *
     * @param file        已通过权限校验的文件
     * @param rangeHeader 可选单段字节范围
     * @return {@link FileContentDTO} 已打开的原件流及范围；调用方必须关闭
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileContentDTO open(SysFile file, String rangeHeader) {
        // 1. 解析可选的单段 Range，格式错误或越界时抛出范围无效异常
        FileStorage storage = fileStorageRegistry.get(file.getStorageCode());
        long size = file.getSizeBytes();
        long start = 0;
        long length = size;
        boolean partial = rangeHeader != null;
        if (partial) {
            HttpRange range = parseSingleRange(rangeHeader, size);
            start = range.getRangeStart(size);
            long end = range.getRangeEnd(size);
            if (start >= size || end < start) {
                throw new FileRangeException(size);
            }
            length = end - start + 1;
        }

        // 2. 按范围打开原件流，交给调用方关闭
        try {
            return FileContentDTO.builder()
                .stream(storage.read(file.getObjectKey(), start, length))
                .name(file.getOriginalName())
                .mimeType(file.getMimeType())
                .size(size)
                .offset(start)
                .length(length)
                .partial(partial)
                .build();
        } catch (NoSuchFileException ex) {
            throw BizException.i18n("file.content.missing");
        } catch (IOException ex) {
            log.error("原件读取失败, fileId={}, storageCode={}", file.getId(), file.getStorageCode(), ex);
            throw BizException.i18n("file.storage.failed");
        }
    }

    /**
     * 读取或生成单文件缩略图，不新增文件记录
     * 并发生成时仅首次写入保存，各请求返回自己生成的图片
     *
     * @param file    已通过权限校验的文件
     * @param enabled 上传规则是否开启缩略图
     * @return {@code byte[]} JPEG 缩略图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public byte[] thumbnail(SysFile file, boolean enabled) {
        // 1. 只为开启缩略图且未超过原图大小上限的图片生成
        FileProperties.Thumbnail config = fileProperties.getThumbnail();
        if (!enabled || !FileType.IMAGE.getCode().equals(file.getFileType())
            || file.getSizeBytes() > config.getMaxSourceBytes()) {
            throw BizException.i18n("file.thumbnail.unavailable");
        }
        FileStorage storage = fileStorageRegistry.get(file.getStorageCode());

        // 2. 优先读取已保存的缩略图
        String key = storage.createKey(thumbnailKey(file));
        try (InputStream cached = storage.read(key, 0, 0)) {
            return cached.readAllBytes();
        } catch (NoSuchFileException ex) {
            // 3. 尚未生成时读取原图生成并保存，保存失败不影响本次返回
            byte[] thumbnail = generateThumbnail(storage, file, config);
            saveThumbnail(storage, key, thumbnail);
            return thumbnail;
        } catch (IOException ex) {
            log.error("缩略图读取失败, fileId={}, storageCode={}", file.getId(), file.getStorageCode(), ex);
            throw BizException.i18n("file.storage.failed");
        }
    }

    /**
     * 按本次时长生成分享链接，时长同时受上传规则和存储驱动限制；链接不保存
     *
     * @param file            已通过权限校验的文件
     * @param durationSeconds 本次分享秒数
     * @param maxShareSeconds 上传规则允许的最长秒数
     * @return {@link FileShareLinkDTO} 链接及实际到期时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public FileShareLinkDTO share(SysFile file, long durationSeconds, long maxShareSeconds) {
        // 1. 时长不能超过上传规则和存储驱动两者的上限
        FileStorage storage = fileStorageRegistry.get(file.getStorageCode());
        if (storage.maxShareSeconds() == 0) {
            throw BizException.i18n("file.share.unavailable");
        }
        if (durationSeconds <= 0 || durationSeconds > maxShareSeconds
            || durationSeconds > storage.maxShareSeconds()) {
            throw BizException.i18n("file.share.duration");
        }
        try {
            // 2. 原件已不存在时不生成链接；下载文件名用写入对象时保存的响应头，链接中不再覆盖
            if (storage.head(file.getObjectKey()).isEmpty()) {
                throw BizException.i18n("file.content.missing");
            }
            return storage.share(file.getObjectKey(), Duration.ofSeconds(durationSeconds));
        } catch (IllegalArgumentException | IOException ex) {
            log.error("分享链接生成失败, fileId={}, storageCode={}", file.getId(), file.getStorageCode(), ex);
            throw BizException.i18n("file.storage.failed");
        }
    }

    /**
     * 文件登记事务回滚后删除本次写入的原件；删除失败只记录日志
     *
     * @param object 本次写入的原件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public void compensate(StoredFileObjectDTO object) {
        deleteQuietly(object.storageCode(), object.objectKey());
    }

    /**
     * 删除未登记的对象，如直传后核对不通过或到期未确认的对象；删除失败只记录日志
     *
     * @param storageCode 对象所在存储
     * @param objectKey   对象键
     * @return {@code boolean} 已确认对象不存在时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public boolean deleteQuietly(String storageCode, String objectKey) {
        try {
            fileStorageRegistry.get(storageCode).delete(objectKey);
            return true;
        } catch (IOException | RuntimeException ex) {
            log.error("未登记对象删除失败, storageCode={}, objectKey={}", storageCode, objectKey, ex);
            return false;
        }
    }

    /**
     * 删除已逻辑删除文件的原件和缩略图，缩略图删除失败仅记录日志
     *
     * @param file 已逻辑删除的文件
     * @return {@code boolean} 原件已删除时为 true；失败时为 false，文件记录保留到下次重试
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-29
     */
    public boolean purge(SysFile file) {
        // 1. 原件删除失败时返回失败，等待后续清理重试
        FileStorage storage;
        try {
            storage = fileStorageRegistry.get(file.getStorageCode());
            storage.delete(file.getObjectKey());
        } catch (IOException | RuntimeException ex) {
            log.error("已删除文件物理清理失败, fileId={}, storageCode={}", file.getId(), file.getStorageCode(), ex);
            return false;
        }

        // 2. 图片原件删除后再清理缩略图，缩略图失败只告警
        if (FileType.IMAGE.getCode().equals(file.getFileType())) {
            try {
                storage.delete(storage.createKey(thumbnailKey(file)));
            } catch (IOException | RuntimeException ex) {
                log.warn("缩略图清理失败, fileId={}, storageCode={}", file.getId(), file.getStorageCode(), ex);
            }
        }
        return true;
    }

    /**
     * 存储目录的第一段：平台文件为 {@code platform}，租户文件为 {@code tenant/{租户 ID}}；原件和缩略图共用
     *
     * @param tenantId 租户 ID，平台为 null
     * @return {@link String} 不带首尾斜杠的目录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private static String scopeDirectory(Long tenantId) {
        return UserContext.Session.scope(tenantId, Chars.SLASH);
    }

    /**
     * 只接受单段字节范围；格式错误、多段范围或空文件均抛出范围无效异常
     *
     * @param rangeHeader 请求头原文
     * @param size        原件字节数
     * @return {@link HttpRange} 解析出的唯一范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private static HttpRange parseSingleRange(String rangeHeader, long size) {
        List<HttpRange> ranges;
        try {
            ranges = HttpRange.parseRanges(rangeHeader);
        } catch (IllegalArgumentException ex) {
            throw new FileRangeException(size);
        }
        if (ranges.size() != 1 || size == 0) {
            throw new FileRangeException(size);
        }
        return ranges.getFirst();
    }

    /**
     * 生成缩略图路径，格式为 {@code thumb/{platform 或 tenant/租户 ID}/{文件 ID}.jpg}
     *
     * @param file 图片文件
     * @return {@link String} 未加存储前缀的相对路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private static String thumbnailKey(SysFile file) {
        return String.join(Chars.SLASH, THUMBNAIL_DIRECTORY,
            scopeDirectory(file.getTenantId()), file.getId() + THUMBNAIL_EXTENSION);
    }

    /**
     * 读取原图生成缩略图，同时进行的生成任务数受配置限制
     *
     * @param storage 原图所在存储
     * @param file    图片文件
     * @param config  缩略图配置
     * @return {@code byte[]} JPEG 缩略图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private byte[] generateThumbnail(FileStorage storage, SysFile file, FileProperties.Thumbnail config) {
        acquireThumbnailPermit();
        try (InputStream source = storage.read(file.getObjectKey(), 0, file.getSizeBytes())) {
            return FileThumbnailGenerator.generate(source, config.getEdge(), config.getMaxSourcePixels())
                .orElseThrow(() -> BizException.i18n("file.thumbnail.unavailable"));
        } catch (NoSuchFileException ex) {
            throw BizException.i18n("file.content.missing");
        } catch (IOException ex) {
            log.warn("缩略图生成失败, fileId={}, storageCode={}", file.getId(), file.getStorageCode(), ex);
            throw BizException.i18n("file.thumbnail.unavailable");
        } finally {
            thumbnailPermits.release();
        }
    }

    /**
     * 达到并发上限时等待其他缩略图任务结束；超时或线程中断时放弃本次生成
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private void acquireThumbnailPermit() {
        try {
            if (!thumbnailPermits.tryAcquire(THUMBNAIL_WAIT_SECONDS, TimeUnit.SECONDS)) {
                throw BizException.i18n("file.thumbnail.unavailable");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw BizException.i18n("file.thumbnail.unavailable");
        }
    }

    /**
     * 保存缩略图，不覆盖已有对象；保存失败不影响本次返回，下次访问会重新生成
     *
     * @param storage   目标存储
     * @param key       缩略图完整对象键
     * @param thumbnail JPEG 缩略图
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    private static void saveThumbnail(FileStorage storage, String key, byte[] thumbnail) {
        try {
            storage.write(key, new ByteArrayInputStream(thumbnail),
                new FileObjectMetadataDTO(thumbnail.length, FileThumbnailGenerator.MIME_TYPE, null));
        } catch (FileAlreadyExistsException ex) {
            // 并发请求已经保存了同一文件的缩略图
        } catch (IOException | RuntimeException ex) {
            log.warn("缩略图保存失败, storageCode={}, objectKey={}", storage.code(), key, ex);
        }
    }
}
