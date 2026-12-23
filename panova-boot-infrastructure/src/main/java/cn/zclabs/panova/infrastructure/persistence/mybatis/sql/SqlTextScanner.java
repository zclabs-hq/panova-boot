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

import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.*;

import static cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlChars.*;

/**
 * 不执行 SQL 的文本扫描工具
 * <p>
 * 占位符扫描跳过字符串、注释和引号标识符，资源预检则收集普通及双引号标识符
 * 资源预检不判断标识符是否位于 FROM 或 JOIN，字段名和别名也可能触发候选表匹配，不替代 SQL 语法解析
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public final class SqlTextScanner {

    private SqlTextScanner() {
    }

    /**
     * 统计参与 JDBC 参数绑定的问号
     * <p>
     * 字符串、注释、PostgreSQL 美元字符串和 JSONB 问号运算符中的问号不计入结果
     *
     * @param sql 原始 SQL
     * @return {@code int} JDBC 占位符数量；空串为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static int countJdbcPlaceholders(String sql) {
        return jdbcPlaceholderPositions(sql).length;
    }


    /**
     * 按出现顺序返回参与 JDBC 参数绑定的问号位置，判定规则与 {@link #countJdbcPlaceholders} 一致
     * <p>
     * 一次扫描得到全部位置，供改写 SQL 时批量定位参数，避免逐个参数重复扫描前缀
     *
     * @param sql 原始 SQL
     * @return {@code int[]} 问号的字符下标，升序；空串返回空数组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static int[] jdbcPlaceholderPositions(String sql) {
        if (StringUtils.isBlank(sql)) {
            return new int[0];
        }
        int[] positions = new int[16];
        int count = 0;
        Cursor cursor = new Cursor(sql);
        while (cursor.hasCurrent()) {
            if (cursor.skipNonExecutableSegment()) {
                continue;
            }
            if (cursor.isJdbcPlaceholder()) {
                if (count == positions.length) {
                    positions = Arrays.copyOf(positions, count * 2);
                }
                positions[count++] = cursor.index;
            }
            cursor.advance();
        }
        return Arrays.copyOf(positions, count);
    }

    /**
     * 判断词法收集到的标识符是否匹配候选表名，不据此证明一定访问了该物理表
     * <p>
     * 比较时忽略大小写；对于 {@code schema.table}，完整名称和最后一段表名都参与匹配
     *
     * @param sql        原始 SQL
     * @param tableNames 登记表物理名
     * @return {@code boolean} 命中任一登记表时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static boolean mentionsAny(String sql, Collection<String> tableNames) {
        if (StringUtils.isBlank(sql) || ObjectUtils.isEmpty(tableNames)) {
            return false;
        }
        Set<String> targets = new LinkedHashSet<>();
        for (String name : tableNames) {
            if (StringUtils.isNotBlank(name)) {
                targets.add(name.toLowerCase(Locale.ROOT));
            }
        }
        if (targets.isEmpty()) {
            return false;
        }
        // 只匹配词法扫描出的标识符，字符串正文中的表名不触发资源改写
        for (String identifier : extractIdentifiers(sql)) {
            String normalized = identifier.toLowerCase(Locale.ROOT);
            if (matchesTableName(normalized, targets)) {
                return true;
            }
        }
        return false;
    }

    /**
     * 判断标识符的完整名称或最后一段是否命中登记表
     *
     * @param identifier 已转为小写的 SQL 标识符
     * @param targets    已转为小写的登记表名
     * @return {@code boolean} 命中登记表时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static boolean matchesTableName(String identifier, Set<String> targets) {
        if (targets.contains(identifier)) {
            return true;
        }
        int qualifier = identifier.lastIndexOf(QUALIFIER_SEPARATOR);
        return qualifier >= 0 && targets.contains(identifier.substring(qualifier + 1));
    }

    /**
     * 提取 SQL 中的标识符，供物理表名保守检查使用
     * <p>
     * 普通标识符保留限定符中的点号，双引号标识符会解除成对双引号转义；字符串和注释不会进入结果
     *
     * @param sql 原始 SQL
     * @return {@link List} 标识符列表，保序、可重复
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    static List<String> extractIdentifiers(String sql) {
        List<String> identifiers = new ArrayList<>();
        Cursor cursor = new Cursor(sql);
        while (cursor.hasCurrent()) {
            // 先跳过字面量和注释，再读取加引号或普通标识符，避免正文产生伪命中
            if (cursor.skipLiteralOrComment()) {
                continue;
            }
            String quotedIdentifier = cursor.readQuotedIdentifier();
            if (quotedIdentifier != null) {
                if (StringUtils.isNotBlank(quotedIdentifier)) {
                    identifiers.add(quotedIdentifier);
                }
                continue;
            }
            String identifier = cursor.readIdentifier();
            if (identifier != null) {
                identifiers.add(identifier);
                continue;
            }
            cursor.advance();
        }
        return identifiers;
    }

    /**
     * SQL 字符级游标，集中处理字符串、注释、引号转义和 JSONB 问号
     * <p>
     * 外层方法只负责计数或收集标识符
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static final class Cursor {

        /**
         * 不能出现在问号两侧的 SQL 关键字，用来区分 JDBC 占位符和 PostgreSQL JSONB 问号运算符
         */
        private static final Set<String> NON_VALUE_KEYWORDS = Set.of(
            "AND", "AS", "BETWEEN", "BY", "DELETE", "ELSE", "END", "FROM", "GROUP", "HAVING", "IN", "INSERT",
            "ILIKE", "IS", "JOIN", "LIKE", "LIMIT", "OFFSET", "ON", "OR", "ORDER", "RETURNING", "SELECT", "SET", "THEN",
            "UNION", "UPDATE", "VALUES", "WHEN", "WHERE");

        /**
         * 当前扫描的 SQL 原文
         */
        private final String sql;

        /**
         * 当前扫描位置，以字符下标计
         */
        private int index;

        /**
         * 从 SQL 起始位置创建扫描游标
         *
         * @param sql 待扫描的 SQL 文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private Cursor(String sql) {
            this(sql, 0);
        }

        /**
         * 从指定偏移创建游标，偏移被限制在文本范围内
         *
         * @param sql   待扫描的 SQL 文本
         * @param index 起始字符偏移
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private Cursor(String sql, int index) {
            this.sql = sql;
            this.index = Math.clamp(index, 0, sql.length());
        }

        /**
         * 判断当前位置是否仍有字符
         *
         * @return {@code boolean} 仍可读取字符时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean hasCurrent() {
            return index < sql.length();
        }

        /**
         * 游标向后移动一个字符
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private void advance() {
            advance(1);
        }

        /**
         * 跳过不参与 JDBC 占位符判断的片段
         * <p>
         * 除字符串和注释外，双引号标识符也会被跳过，因为其中的问号只是名称的一部分
         *
         * @return {@code boolean} 已跳过一个完整片段时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean skipNonExecutableSegment() {
            if (skipLiteralOrComment()) {
                return true;
            }
            if (!currentIs(IDENTIFIER_QUOTE)) {
                return false;
            }
            skipQuoted(IDENTIFIER_QUOTE);
            return true;
        }

        /**
         * 跳过字符串或注释；双引号标识符留给表名扫描读取
         *
         * @return {@code boolean} 已跳过一个完整片段时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean skipLiteralOrComment() {
            if (skipComment()) {
                return true;
            }
            if (currentIs(STRING_QUOTE)) {
                skipQuoted(STRING_QUOTE);
                return true;
            }
            String dollarTag = dollarTag();
            if (dollarTag == null) {
                return false;
            }
            skipDollarString(dollarTag);
            return true;
        }

        /**
         * 根据引号、注释及问号两侧的词法片段判断 JDBC 占位符，不执行完整 SQL 语义分析
         *
         * @return {@code boolean} 是 JDBC 参数占位符时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean isJdbcPlaceholder() {
            return currentIs(JDBC_PLACEHOLDER) && !isJsonbQuestionOperator();
        }

        /**
         * 读取双引号标识符，并解除连续双引号转义
         *
         * @return {@link String} 标识符；当前位置不是双引号时返回 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private String readQuotedIdentifier() {
            // 1. 不是双引号则不是标识符
            if (!currentIs(IDENTIFIER_QUOTE)) {
                return null;
            }
            advance();
            StringBuilder identifier = new StringBuilder();
            // 2. 连续双引号当转义，单独双引号结束
            while (hasCurrent()) {
                char value = current();
                advance();
                if (value != IDENTIFIER_QUOTE) {
                    identifier.append(value);
                    continue;
                }
                if (currentIs(IDENTIFIER_QUOTE)) {
                    identifier.append(IDENTIFIER_QUOTE);
                    advance();
                    continue;
                }
                return identifier.toString();
            }
            return identifier.toString();
        }

        /**
         * 读取普通 SQL 标识符，限定符中的点号会被保留
         *
         * @return {@link String} 标识符；当前位置不是标识符起始字符时返回 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private String readIdentifier() {
            if (hasCurrent() && isIdentifierStart(current())) {
                int start = index;
                do {
                    advance();
                } while (hasCurrent() && isIdentifierPart(current()));
                return sql.substring(start, index);
            }
            return null;
        }

        /**
         * 跳过当前位置的行注释或块注释
         *
         * @return {@code boolean} 当前位置为注释并已跳过时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean skipComment() {
            if (startsWith(LINE_COMMENT_DASH, LINE_COMMENT_DASH)) {
                skipLineComment();
                return true;
            }
            if (startsWith(BLOCK_COMMENT_SLASH, BLOCK_COMMENT_STAR)) {
                skipBlockComment();
                return true;
            }
            return false;
        }

        /**
         * 跳到当前行注释的换行符或文本末尾
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private void skipLineComment() {
            advance(2);
            while (hasCurrent() && !currentIs(LINE_FEED) && !currentIs(CARRIAGE_RETURN)) {
                advance();
            }
        }

        /**
         * 跳过块注释，支持 PostgreSQL 嵌套块注释
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private void skipBlockComment() {
            int depth = 1;
            advance(2);
            while (hasCurrent() && depth > 0) {
                if (startsWith(BLOCK_COMMENT_SLASH, BLOCK_COMMENT_STAR)) {
                    depth += 1;
                    advance(2);
                    continue;
                }
                if (startsWith(BLOCK_COMMENT_STAR, BLOCK_COMMENT_SLASH)) {
                    depth -= 1;
                    advance(2);
                    continue;
                }
                advance();
            }
        }

        /**
         * 跳过成对引号片段，连续相同引号作为转义，不单独处理反斜杠转义字符串
         *
         * @param quote 当前片段使用的引号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private void skipQuoted(char quote) {
            advance();
            while (hasCurrent()) {
                if (!currentIs(quote)) {
                    advance();
                    continue;
                }
                advance();
                if (currentIs(quote)) {
                    advance();
                    continue;
                }
                return;
            }
        }

        /**
         * 读取当前位置的 PostgreSQL 美元字符串标签
         *
         * @return {@link String} 完整标签；当前位置不能组成标签时返回 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private String dollarTag() {
            if (!currentIs(DOLLAR_QUOTE)) {
                return null;
            }
            int tagEnd = index + 1;
            while (tagEnd < sql.length()) {
                char value = sql.charAt(tagEnd);
                if (value == DOLLAR_QUOTE) {
                    return sql.substring(index, tagEnd + 1);
                }
                if (!(Character.isLetterOrDigit(value) || value == IDENTIFIER_UNDERSCORE)) {
                    return null;
                }
                tagEnd += 1;
            }
            return null;
        }

        /**
         * 跳过已确认标签的 PostgreSQL 美元字符串
         *
         * @param tag 起止位置使用的完整标签
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private void skipDollarString(String tag) {
            int contentStart = index + tag.length();
            int close = sql.indexOf(tag, contentStart);
            index = close < 0 ? sql.length() : close + tag.length();
        }

        /**
         * 按后续字符或问号两侧是否像值表达式，识别 JSONB 问号运算符
         * 这是词法判定，不根据数据库列类型确认运算符语义
         *
         * @return {@code boolean} 是 JSONB 运算符时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean isJsonbQuestionOperator() {
            if (nextIs(JSONB_ANY) || nextIs(JSONB_ALL)) {
                return true;
            }
            int after = nextExecutableIndex(index + 1);
            return after < sql.length() && startsSqlValueAt(after) && previousPartIsSqlValue(index - 1);
        }

        /**
         * 向后查找第一个参与 SQL 执行的字符，空白和注释会被跳过
         *
         * @param start 查找起始位置
         * @return {@code int} 有效字符位置；没有时返回 SQL 长度
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private int nextExecutableIndex(int start) {
            Cursor lookahead = new Cursor(sql, start);
            while (lookahead.hasCurrent()) {
                if (Character.isWhitespace(lookahead.current())) {
                    lookahead.advance();
                    continue;
                }
                if (lookahead.skipComment()) {
                    continue;
                }
                return lookahead.index;
            }
            return sql.length();
        }

        /**
         * 判断指定位置能否开始一个 SQL 值或列名
         *
         * @param position 待检查位置
         * @return {@code boolean} 可以开始值或列名时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean startsSqlValueAt(int position) {
            char value = sql.charAt(position);
            if (value == STRING_QUOTE || value == IDENTIFIER_QUOTE || value == DOLLAR_QUOTE
                || value == JDBC_PLACEHOLDER || value == LEFT_PAREN || value == LEFT_BRACKET || Character.isDigit(value)) {
                return true;
            }
            if (isIdentifierStart(value)) {
                int end = position + 1;
                while (end < sql.length() && isIdentifierPart(sql.charAt(end))) {
                    end += 1;
                }
                String part = sql.substring(position, end);
                return !NON_VALUE_KEYWORDS.contains(part.toUpperCase(Locale.ROOT));
            }
            return false;
        }

        /**
         * 判断指定位置之前是否以 SQL 值或列名结束
         *
         * @param position 向前查找的起始位置
         * @return {@code boolean} 前一段内容是值或列名时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean previousPartIsSqlValue(int position) {
            // 1. 回跳空白
            int cursor = position;
            while (cursor >= 0 && Character.isWhitespace(sql.charAt(cursor))) {
                cursor -= 1;
            }
            if (cursor < 0) {
                return false;
            }
            char value = sql.charAt(cursor);
            // 2. 右括号或方括号视为值
            if (value == RIGHT_PAREN || value == RIGHT_BRACKET) {
                return true;
            }
            if (!isIdentifierPart(value)) {
                return false;
            }
            int start = cursor;
            while (start > 0 && isIdentifierPart(sql.charAt(start - 1))) {
                start -= 1;
            }
            // 3. 标识符且不是非值关键字
            String part = sql.substring(start, cursor + 1);
            return !NON_VALUE_KEYWORDS.contains(part.toUpperCase(Locale.ROOT));
        }

        /**
         * 读取当前字符，调用前须确认尚未到达文本末尾
         *
         * @return {@code char} 当前字符
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private char current() {
            return sql.charAt(index);
        }

        /**
         * 检查当前字符是否匹配，文本末尾视为不匹配
         *
         * @param expected 待匹配字符
         * @return {@code boolean} 当前字符是否匹配
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean currentIs(char expected) {
            return hasCurrent() && current() == expected;
        }

        /**
         * 检查下一字符是否匹配，越界时返回 false
         *
         * @param expected 待匹配字符
         * @return {@code boolean} 下一字符是否匹配
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean nextIs(char expected) {
            return index + 1 < sql.length() && sql.charAt(index + 1) == expected;
        }

        /**
         * 判断当前位置是否为指定的双字符标记
         *
         * @param first  标记首字符
         * @param second 标记次字符
         * @return {@code boolean} 双字符是否匹配
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private boolean startsWith(char first, char second) {
            return currentIs(first) && nextIs(second);
        }

        /**
         * 向前移动指定字符数，最大移动到文本末尾
         *
         * @param count 需要跳过的字符数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private void advance(int count) {
            index = Math.min(sql.length(), index + count);
        }

        /**
         * 识别未加引号标识符允许的首字符
         *
         * @param value 待检查字符
         * @return {@code boolean} 字母或下划线时为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private static boolean isIdentifierStart(char value) {
            return Character.isLetter(value) || value == IDENTIFIER_UNDERSCORE;
        }

        /**
         * 识别标识符后续字符，包括限定名称中的分隔点
         *
         * @param value 待检查字符
         * @return {@code boolean} 字母、数字、下划线或点时为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-17
         */
        private static boolean isIdentifierPart(char value) {
            return Character.isLetterOrDigit(value) || value == IDENTIFIER_UNDERSCORE
                || value == QUALIFIER_SEPARATOR;
        }
    }
}
