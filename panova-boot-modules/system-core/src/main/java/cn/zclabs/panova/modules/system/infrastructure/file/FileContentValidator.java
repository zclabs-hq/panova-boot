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
import org.apache.commons.lang3.StringUtils;
import org.springframework.http.MediaType;
import org.springframework.http.MediaTypeFactory;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Locale;
import java.util.Map;

/**
 * 校验上传文件名和已知格式的文件头，不信任客户端 Content-Type
 * Office 仅检查 ZIP 容器头，允许的扩展名由系统设置决定，MIME 使用 Spring 内置定义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-09
 */
public final class FileContentValidator {
    /**
     * 文件名数据库长度
     */
    private static final int MAX_NAME_LENGTH = 255;

    /**
     * 扩展名数据库长度
     */
    private static final int MAX_EXTENSION_LENGTH = 16;

    /**
     * 类型识别使用的文件头长度
     */
    public static final int HEADER_BYTES = 8192;

    /**
     * 未识别格式统一作为二进制附件处理
     */
    private static final String BINARY_MIME_TYPE = "application/octet-stream";

    /**
     * PNG 识别需要保留的最小头部长度
     */
    private static final int PNG_MIN_HEADER_BYTES = 8;

    /**
     * PNG 签名的前 6 个字节
     */
    private static final byte[] PNG_PREFIX = {(byte) 0x89, 'P', 'N', 'G', '\r', '\n'};

    /**
     * JPEG 的 SOI 标记及下一个标记的前缀
     */
    private static final byte[] JPEG_PREFIX = {(byte) 0xff, (byte) 0xd8, (byte) 0xff};

    /**
     * RIFF 容器的格式标识位于长度字段之后
     */
    private static final int RIFF_FORMAT_OFFSET = 8;

    /**
     * MP4 盒子的类型标识位于长度字段之后
     */
    private static final int MP4_BOX_TYPE_OFFSET = 4;

    /**
     * MPEG 音频同步头至少包含两个字节
     */
    private static final int MPEG_SYNC_BYTES = 2;

    /**
     * MPEG 同步字的首字节全部置位
     */
    private static final byte MPEG_SYNC_PREFIX = (byte) 0xff;

    /**
     * MPEG 同步字在第二字节中占用的高三位
     */
    private static final int MPEG_SYNC_SUFFIX_MASK = 0xe0;

    /**
     * 文本头部包含零字节时按二进制内容拒绝
     */
    private static final char NUL_CHARACTER = '\0';

    /**
     * Spring mime.types 未收录、但默认上传规则包含的扩展名
     */
    private static final Map<String, String> EXTRA_MIME = Map.of("gz", "application/gzip");

    private FileContentValidator() {
    }

    /**
     * 验证原始文件名，拒绝路径分隔符和控制字符
     *
     * @param value 待校验值
     * @return {@link String} 去除首尾空白的有效文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public static String name(String value) {
        if (StringUtils.isBlank(value) || value.length() > MAX_NAME_LENGTH
            || value.contains(Chars.SLASH)
            || value.contains(Chars.BACKSLASH)
            || value.chars().anyMatch(Character::isISOControl)) {
            throw BizException.i18n("file.name.invalid");
        }
        return value.trim();
    }

    /**
     * 提取小写扩展名，允许无扩展名文件
     *
     * @param name 原始名称
     * @return {@link String} 小写扩展名，无扩展名时为空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public static String extension(String name) {
        int dot = name.lastIndexOf(Chars.DOT);
        String extension = dot < 0 ? Chars.EMPTY : name.substring(dot + 1).toLowerCase(Locale.ROOT);
        if (extension.length() > MAX_EXTENSION_LENGTH) {
            throw BizException.i18n("file.type.invalid");
        }
        return extension;
    }

    /**
     * 按文件头核对扩展名，文件头与扩展名不符时拒绝上传
     *
     * @param bytes     文件开头最多 {@link #HEADER_BYTES} 个字节
     * @param extension 小写扩展名
     * @return {@link String} 扩展名对应的 MIME；未收录的扩展名为 application/octet-stream
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public static String mime(byte[] bytes, String extension) {
        String ascii = new String(bytes, StandardCharsets.ISO_8859_1);
        boolean matches = switch (extension) {
            case "png" -> bytes.length >= PNG_MIN_HEADER_BYTES && startsWith(bytes, PNG_PREFIX);
            case "jpg", "jpeg" -> startsWith(bytes, JPEG_PREFIX);
            case "gif" -> ascii.startsWith("GIF87a") || ascii.startsWith("GIF89a");
            case "webp" -> ascii.startsWith("RIFF") && ascii.startsWith("WEBP", RIFF_FORMAT_OFFSET);
            case "pdf" -> ascii.startsWith("%PDF-");
            case "zip", "docx", "xlsx", "pptx" -> ascii.startsWith("PK");
            case "mp4" -> ascii.startsWith("ftyp", MP4_BOX_TYPE_OFFSET);
            case "mp3" -> ascii.startsWith("ID3") || hasMpegSync(bytes);
            case "wav" -> ascii.startsWith("RIFF") && ascii.startsWith("WAVE", RIFF_FORMAT_OFFSET);
            case "txt", "csv" -> ascii.indexOf(NUL_CHARACTER) < 0;
            default -> true;
        };
        if (!matches) {
            throw BizException.i18n("file.type.invalid");
        }
        return expectedMime(extension);
    }

    /**
     * 扩展名对应的 MIME，用于浏览器直传时预先签入 Content-Type；文件头在上传完成后再用 {@link #mime(byte[], String)} 核对
     *
     * @param extension 小写扩展名
     * @return {@link String} 扩展名对应的 MIME；未收录的扩展名为 application/octet-stream
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    public static String expectedMime(String extension) {
        return MediaTypeFactory.getMediaType("file.%s".formatted(extension))
            .map(MediaType::toString)
            .orElseGet(() -> EXTRA_MIME.getOrDefault(extension, BINARY_MIME_TYPE));
    }

    /**
     * 判断文件头是否以指定字节开头，长度不足时视为不匹配
     *
     * @param content 文件头
     * @param prefix  需要匹配的字节
     * @return {@code boolean} 是否匹配
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static boolean startsWith(byte[] content, byte[] prefix) {
        return content.length >= prefix.length
            && Arrays.equals(content, 0, prefix.length, prefix, 0, prefix.length);
    }

    /**
     * 识别不带 ID3 标签的 MP3：首字节 0xFF，第二字节高 3 位全为 1
     *
     * @param content 文件头
     * @return {@code boolean} 是否以 MPEG 帧同步字开头
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-09
     */
    private static boolean hasMpegSync(byte[] content) {
        return content.length >= MPEG_SYNC_BYTES
            && content[0] == MPEG_SYNC_PREFIX
            && (content[1] & MPEG_SYNC_SUFFIX_MASK) == MPEG_SYNC_SUFFIX_MASK;
    }


}
