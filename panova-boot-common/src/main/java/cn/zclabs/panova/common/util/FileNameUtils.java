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

package cn.zclabs.panova.common.util;

import cn.zclabs.panova.common.constants.Chars;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.util.Locale;
import java.util.regex.Pattern;

/**
 * 文件名清理与扩展名提取工具类
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class FileNameUtils {

    /**
     * 文件名中需要清理的控制字符和各平台保留的字符
     */
    public static final Pattern INVALID_FILENAME_CHARS = Pattern.compile("[\\\\/:*?\"<>|\\p{Cntrl}]+");

    private FileNameUtils() {
    }

    /**
     * 去掉路径前缀，返回末级文件名；输入为空白时返回空串
     *
     * @param fileName 文件名，可包含路径
     * @return {@link String} 不含目录路径的文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String baseName(String fileName) {
        if (StringUtils.isBlank(fileName)) {
            return Chars.EMPTY;
        }
        int separatorIndex = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        return separatorIndex >= 0 ? fileName.substring(separatorIndex + 1) : fileName;
    }

    /**
     * 提取小写的扩展名（不含点号），无扩展名或以点结尾时返回空串
     *
     * @param fileName 文件名，可包含路径
     * @return {@link String} 小写扩展名，无扩展名时返回空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String extension(String fileName) {
        String name = baseName(fileName).trim();
        int dotIndex = name.lastIndexOf('.');
        if (dotIndex <= 0 || dotIndex == name.length() - 1) {
            return Chars.EMPTY;
        }
        return name.substring(dotIndex + 1).toLowerCase(Locale.ROOT);
    }

    /**
     * 去掉文件名末尾的扩展名部分（保留目录前缀），以点开头的隐藏文件名保持原样
     *
     * @param fileName 原始文件名或路径
     * @return {@link String} 不含末尾扩展名的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String stripExtension(String fileName) {
        if (StringUtils.isBlank(fileName)) {
            return Chars.EMPTY;
        }
        int separatorIndex = Math.max(fileName.lastIndexOf('/'), fileName.lastIndexOf('\\'));
        int dotIndex = fileName.lastIndexOf('.');
        return dotIndex > separatorIndex + 1 ? fileName.substring(0, dotIndex) : fileName;
    }

    /**
     * 仅在文件名以指定后缀结尾时移除该后缀
     *
     * @param fileName 原始文件名
     * @param suffix   待剥离的后缀（如 {@code .html}）
     * @return {@link String} 剥离后缀后的文件名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String stripSuffix(String fileName, String suffix) {
        return Strings.CS.removeEnd(StringUtils.defaultString(fileName), suffix);
    }

    /**
     * 提取并清洗文件名主体（去掉目录前缀、扩展名及非法字符），空白时回退默认值
     *
     * @param fileName 原始文件名
     * @param fallback 清洗后为空白时的默认名称
     * @return {@link String} 安全可用的文件基名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String sanitizeBaseName(String fileName, String fallback) {
        String stripped = stripExtension(baseName(fileName));
        String cleaned = INVALID_FILENAME_CHARS.matcher(stripped).replaceAll(Chars.UNDERSCORE).trim();
        return StringUtils.isBlank(cleaned) ? fallback : cleaned;
    }
}
