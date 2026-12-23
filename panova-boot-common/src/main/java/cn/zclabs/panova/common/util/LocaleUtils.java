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

import java.util.List;
import java.util.Locale;

/**
 * 统一导入导出和多语言文案使用的语言及区域编码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class LocaleUtils {

    /**
     * 默认简体中文语言标签
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final String DEFAULT_TAG = "zh-CN";

    /**
     * 美式英文语言标签
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final String EN_US_TAG = "en-US";

    /**
     * 系统内置默认语言区域
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final Locale DEFAULT_LOCALE = Locale.SIMPLIFIED_CHINESE;

    /**
     * 当前支持的模板与导出语言标签列表（按默认展示顺序排列）
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final List<String> SUPPORTED_TAGS = List.of(DEFAULT_TAG, EN_US_TAG);

    private LocaleUtils() {
    }

    /**
     * 判断给定语言标签是否属于受支持的模板或导出语言
     *
     * @param locale 语言标签文本
     * @return {@code boolean} 标签非空且规范化后在支持列表中时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static boolean isSupportedTag(String locale) {
        return StringUtils.isNotBlank(locale) && SUPPORTED_TAGS.contains(normalizeTag(locale));
    }

    /**
     * 将语言标签规范化为 BCP-47 格式，空白时使用 {@link #DEFAULT_TAG}
     *
     * @param locale 原始语言标签（允许下划线分隔或大小写混用）
     * @return {@link String} 规范化的语言标签，无法识别时保留去除首尾空白、改用连字符分隔的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String normalizeTag(String locale) {
        String trimmed = StringUtils.trimToNull(locale);
        if (trimmed == null) {
            return DEFAULT_TAG;
        }
        String hyphenated = Strings.CS.replace(trimmed, Chars.UNDERSCORE, Chars.HYPHEN);
        if (DEFAULT_TAG.equalsIgnoreCase(hyphenated)) {
            return DEFAULT_TAG;
        }
        if (EN_US_TAG.equalsIgnoreCase(hyphenated)) {
            return EN_US_TAG;
        }
        Locale parsed = Locale.forLanguageTag(hyphenated);
        String tag = parsed.toLanguageTag();
        return "und".equals(tag) ? hyphenated : tag;
    }

    /**
     * 将 {@link Locale} 统一为系统支持的区域，英文使用 {@link Locale#US}，其余使用 {@link #DEFAULT_LOCALE}
     *
     * @param locale 原始区域对象，允许为空
     * @return {@link Locale} 归并后的区域对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Locale normalize(Locale locale) {
        return isEnglish(locale) ? Locale.US : DEFAULT_LOCALE;
    }

    /**
     * 将语言标签解析为 {@link Locale}，标签为空或无法识别时使用 {@link #DEFAULT_LOCALE}
     *
     * @param locale 语言标签文本，允许为空
     * @return {@link Locale} 解析结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Locale parse(String locale) {
        if (StringUtils.isBlank(locale)) {
            return DEFAULT_LOCALE;
        }
        Locale parsed = Locale.forLanguageTag(normalizeTag(locale));
        return StringUtils.isBlank(parsed.getLanguage()) ? DEFAULT_LOCALE : parsed;
    }

    /**
     * 解析语言标签并归并为系统支持的标准 {@link Locale}
     *
     * @param locale 语言标签文本，允许为空
     * @return {@link Locale} 仅返回 {@link Locale#US} 或 {@link #DEFAULT_LOCALE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static Locale parseNormalized(String locale) {
        return normalize(parse(locale));
    }

    /**
     * 判断给定 {@link Locale} 的语言是否为英文
     *
     * @param locale 区域对象，允许为空
     * @return {@code boolean} 语言为英文时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static boolean isEnglish(Locale locale) {
        return locale != null && Locale.ENGLISH.getLanguage().equalsIgnoreCase(locale.getLanguage());
    }

    /**
     * 返回语言标签在支持列表中的排序权重，未识别语言排在最后
     *
     * @param locale 语言标签文本
     * @return {@code int} 排序权重，数值越小越靠前
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static int orderOf(String locale) {
        if (StringUtils.isBlank(locale)) {
            return SUPPORTED_TAGS.size();
        }
        int index = SUPPORTED_TAGS.indexOf(normalizeTag(locale));
        return index >= 0 ? index : SUPPORTED_TAGS.size();
    }
}
