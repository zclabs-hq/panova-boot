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

/**
 * SQL 扫描器使用的字符常量，不放入通用字符表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SqlChars {

    /**
     * JDBC 参数占位符，字符串、注释和 PostgreSQL JSONB 运算符中的问号不算占位符
     */
    public static final char JDBC_PLACEHOLDER = '?';

    /**
     * 表别名与列名之间的点，例如 {@code orders.id}
     */
    public static final char QUALIFIER_SEPARATOR = '.';

    /**
     * SQL 字符串定界符，连续两个单引号表示转义
     */
    public static final char STRING_QUOTE = '\'';

    /**
     * SQL 标识符定界符，连续两个双引号表示标识符内的转义双引号
     */
    public static final char IDENTIFIER_QUOTE = '"';

    /**
     * PostgreSQL 由美元符包围的字符串标签起止字符，例如 {@code $$...$$}
     */
    public static final char DOLLAR_QUOTE = '$';

    /**
     * 行注释 {@code --} 的组成字符
     */
    public static final char LINE_COMMENT_DASH = '-';

    /**
     * 块注释 {@code /* ... *&#47;} 的斜杠
     */
    public static final char BLOCK_COMMENT_SLASH = '/';

    /**
     * 块注释 {@code /* ... *&#47;} 的星号
     */
    public static final char BLOCK_COMMENT_STAR = '*';

    /**
     * 换行符，用来结束行注释
     */
    public static final char LINE_FEED = '\n';

    /**
     * 回车符，用来兼容以 CR 或 CRLF 结束的行注释
     */
    public static final char CARRIAGE_RETURN = '\r';

    /**
     * 不加引号的 SQL 标识符允许使用的下划线
     */
    public static final char IDENTIFIER_UNDERSCORE = '_';

    /**
     * SQL 多语句分隔符，受控 JOIN ON 条件中不允许出现
     */
    public static final char STATEMENT_SEPARATOR = ';';

    /**
     * PostgreSQL JSONB 的 {@code ?|} 运算符后半部分
     */
    public static final char JSONB_ANY = '|';

    /**
     * PostgreSQL JSONB 的 {@code ?&} 运算符后半部分
     */
    public static final char JSONB_ALL = '&';

    /**
     * SQL 表达式左圆括号
     */
    public static final char LEFT_PAREN = '(';

    /**
     * SQL 表达式右圆括号
     */
    public static final char RIGHT_PAREN = ')';

    /**
     * SQL 数组或下标表达式左方括号
     */
    public static final char LEFT_BRACKET = '[';

    /**
     * SQL 数组或下标表达式右方括号
     */
    public static final char RIGHT_BRACKET = ']';

    /**
     * 扫描越界时的哨兵值，表示当前位置没有下一个字符
     */
    public static final char NO_NEXT_CHAR = '\0';
}
