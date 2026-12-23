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

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.apache.commons.lang3.StringUtils;

import java.util.regex.Pattern;

import static cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlChars.*;

/**
 * 提供受限标识符格式和外层引号处理，不判断名称是否属于数据库关键字或实际表列
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SqlIdentifiers {

    /**
     * 不加引号的 SQL 标识符格式，允许字母或下划线开头，后续可使用数字和美元符
     */
    public static final Pattern PATTERN = Pattern.compile("[A-Za-z_][A-Za-z0-9_$]*");

    /**
     * 动态表名和列名采用的受限格式，不允许空白、引号、注释或语句分隔符
     *
     * @since 1.0.0 - 2026-01-17
     */
    private static final Pattern LOWERCASE_PATTERN = Pattern.compile("[a-z_][a-z0-9_]*");

    /**
     * 检查整个名称是否只包含小写字母、数字和下划线，首字符不能为数字
     *
     * @param identifier 原始名称，可为空
     * @return {@code boolean} 符合受限标识符规则时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static boolean isLowercaseIdentifier(String identifier) {
        return StringUtils.isNotBlank(identifier) && LOWERCASE_PATTERN.matcher(identifier).matches();
    }

    /**
     * 去除首尾空白和一层配对双引号，不解除内部双引号转义，也不校验名称格式
     *
     * @param identifier 非空标识符文本
     * @return {@link String} 去引号后的标识符
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String unquote(String identifier) {
        String trimmed = identifier.trim();
        if (trimmed.length() >= 2 && trimmed.charAt(0) == IDENTIFIER_QUOTE && trimmed.charAt(trimmed.length() - 1) == IDENTIFIER_QUOTE) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }

    /**
     * 判断字符能否作为未加引号标识符的首字符
     *
     * @param value 待检查字符
     * @return {@code boolean} 可以作为首字符时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static boolean isStart(char value) {
        return Character.isLetter(value) || value == IDENTIFIER_UNDERSCORE;
    }

    /**
     * 判断字符能否出现在未加引号的标识符中
     *
     * @param value 待检查字符
     * @return {@code boolean} 可以作为标识符字符时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static boolean isPart(char value) {
        return Character.isLetterOrDigit(value) || value == IDENTIFIER_UNDERSCORE || value == DOLLAR_QUOTE;
    }

    /**
     * 把下划线分隔的列名或别名转成驼峰属性名，下划线后的字符转大写，其余字符原样保留
     *
     * @param identifier 非空标识符文本
     * @return {@link String} 驼峰属性名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static String toCamel(String identifier) {
        StringBuilder result = new StringBuilder(identifier.length());
        boolean upper = false;
        for (char current : identifier.toCharArray()) {
            if (current == IDENTIFIER_UNDERSCORE) {
                upper = true;
            } else if (upper) {
                result.append(Character.toUpperCase(current));
                upper = false;
            } else {
                result.append(current);
            }
        }
        return result.toString();
    }
}
