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

package cn.zclabs.panova.infrastructure.persistence.mybatis.sql;

import cn.zclabs.panova.common.constants.Chars;
import org.apache.commons.lang3.StringUtils;

/**
 * PostgreSQL {@code LIKE} / {@code ILIKE} 通配符转义
 * <p>
 * 用户输入里的 {@code %}、{@code _}、反斜杠若原样拼进模式，会被当成通配符扩大匹配范围
 * 默认转义符是反斜杠，须先转义反斜杠本身；手写 SQL 时建议同时写 {@code ESCAPE '\'}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public final class SqlLikeUtils {

    private SqlLikeUtils() {
    }

    /**
     * 转义 LIKE 模式中的通配符，使文本按字面量匹配
     *
     * @param value 原始文本；{@code null} 原样返回
     * @return {@link String} 转义后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String escape(String value) {
        if (value == null) {
            return null;
        }
        return value.replace(Chars.BACKSLASH, Chars.BACKSLASH + Chars.BACKSLASH)
            .replace(Chars.PERCENT, Chars.BACKSLASH + Chars.PERCENT)
            .replace(Chars.UNDERSCORE, Chars.BACKSLASH + Chars.UNDERSCORE);
    }

    /**
     * 生成包含匹配模式 {@code %value%}
     *
     * @param value 原始文本
     * @return {@link String} LIKE 模式，空引用或空字符串原样返回，纯空白仍参与模式构造
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String contains(String value) {
        if (StringUtils.isEmpty(value)) {
            return value;
        }
        return Chars.PERCENT + escape(value) + Chars.PERCENT;
    }

    /**
     * 生成前缀匹配模式 {@code value%}
     *
     * @param value 原始文本
     * @return {@link String} LIKE 模式，空引用或空字符串原样返回，纯空白仍参与模式构造
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String startsWith(String value) {
        if (StringUtils.isEmpty(value)) {
            return value;
        }
        return escape(value) + Chars.PERCENT;
    }

    /**
     * 生成后缀匹配模式 {@code %value}
     *
     * @param value 原始文本
     * @return {@link String} LIKE 模式，空引用或空字符串原样返回，纯空白仍参与模式构造
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String endsWith(String value) {
        if (StringUtils.isEmpty(value)) {
            return value;
        }
        return Chars.PERCENT + escape(value);
    }
}
