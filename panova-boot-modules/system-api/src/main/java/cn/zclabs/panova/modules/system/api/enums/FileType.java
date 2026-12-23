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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ContractEnum;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

import java.util.Locale;
import java.util.Set;

/**
 * 前后端共用的文件分类代码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Getter
@RequiredArgsConstructor
@ContractEnum(dict = true)
public enum FileType {
    /**
     * 可在浏览器绘制的图片
     */
    IMAGE("image"),
    /**
     * 文本、PDF 与办公文档
     */
    DOCUMENT("document"),
    /**
     * 视频
     */
    VIDEO("video"),
    /**
     * 音频
     */
    AUDIO("audio"),
    /**
     * 压缩归档
     */
    ARCHIVE("archive"),
    /**
     * 未识别为以上分类的原件
     */
    OTHER("other");

    /**
     * 归为文档的 application 子类型前缀：PDF、RTF、旧版 Office、OOXML 和 OpenDocument
     */
    private static final Set<String> DOCUMENT_SUBTYPE_PREFIXES = Set.of(
        "pdf", "rtf", "msword", "vnd.ms-", "vnd.openxmlformats-officedocument.", "vnd.oasis.opendocument.");

    /**
     * 归为压缩包的 application 子类型
     */
    private static final Set<String> ARCHIVE_SUBTYPES = Set.of(
        "zip", "gzip", "x-gzip", "x-tar", "x-7z-compressed", "x-rar-compressed", "vnd.rar", "x-bzip", "x-bzip2",
        "x-xz");

    /**
     * 持久化及接口使用的稳定值
     */
    private final String code;

    /**
     * 按 MIME 确定分类；文档和压缩包按 application 子类型区分，其余未识别的归为其他
     *
     * @param mime 服务端识别的 MIME，形如 {@code type/subtype}
     * @return {@link FileType} 文件分类
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public static FileType ofMime(String mime) {
        String normalized = mime.toLowerCase(Locale.ROOT);
        int slash = normalized.indexOf(Chars.SLASH);
        String subtype = normalized.substring(slash + 1);
        return switch (normalized.substring(0, Math.max(slash, 0))) {
            case "image" -> IMAGE;
            case "video" -> VIDEO;
            case "audio" -> AUDIO;
            case "text" -> DOCUMENT;
            case "application" -> {
                if (DOCUMENT_SUBTYPE_PREFIXES.stream().anyMatch(subtype::startsWith)) {
                    yield DOCUMENT;
                }
                yield ARCHIVE_SUBTYPES.contains(subtype) ? ARCHIVE : OTHER;
            }
            default -> OTHER;
        };
    }
}
