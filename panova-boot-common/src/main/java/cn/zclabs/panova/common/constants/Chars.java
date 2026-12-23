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

package cn.zclabs.panova.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 全局通用常量定义，统一管理分隔符、占位符等基础字面量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class Chars {

    /**
     * 空字符串
     */
    public static final String EMPTY = "";

    /**
     * 单个空格
     */
    public static final String SPACE = " ";

    /**
     * 竖线分隔符
     */
    public static final String PIPE = "|";

    /**
     * 英文逗号
     */
    public static final String COMMA = ",";

    /**
     * 英文逗号及其后的空格
     */
    public static final String COMMA_SPACE = ", ";

    /**
     * 英文冒号
     */
    public static final String COLON = ":";

    /**
     * 英文分号
     */
    public static final String SEMICOLON = ";";

    /**
     * 英文分号及其后的空格
     */
    public static final String SEMICOLON_SPACE = "; ";

    /**
     * 中文全角冒号，用于中文提示文本中的标签分隔
     */
    public static final String FULL_WIDTH_COLON = "：";

    /**
     * 中文全角分号，用于中文提示文本中的条目分隔
     */
    public static final String FULL_WIDTH_SEMICOLON = "；";

    /**
     * 顿号，中文并列项的分隔
     */
    public static final String ENUMERATION_COMMA = "、";

    /**
     * 两侧带空格的波浪号，用于展示文本中区间起止值的分隔
     */
    public static final String SPACED_TILDE = " ~ ";

    /**
     * 两侧带空格的间隔号，用于展示文本中标题层级的连接
     */
    public static final String SPACED_MIDDLE_DOT = " · ";

    /**
     * 正斜杠，用于路径分隔
     */
    public static final String SLASH = "/";

    /**
     * 英文句点
     */
    public static final String DOT = ".";

    /**
     * 下划线
     */
    public static final String UNDERSCORE = "_";

    /**
     * 百分号
     */
    public static final String PERCENT = "%";

    /**
     * 星号，用于通配符和脱敏掩码
     */
    public static final String ASTERISK = "*";

    /**
     * 敏感值遮罩，日志脱敏和字段脱敏统一使用
     */
    public static final String MASK = "***";

    /**
     * 固定四位的中段掩码，保留首尾、遮蔽中段时使用，掩码长度与实际遮蔽的字符数无关
     */
    public static final String FOUR_CHAR_MASK = "****";

    /**
     * 反斜杠
     */
    public static final String BACKSLASH = "\\";

    /**
     * 连字符
     */
    public static final String HYPHEN = "-";

    /**
     * 英文双引号
     */
    public static final String DOUBLE_QUOTE = "\"";

    /**
     * 英文单引号
     */
    public static final String SINGLE_QUOTE = "'";

    /**
     * 等号，用于键值对分隔
     */
    public static final String EQUALS = "=";

    /**
     * 与号，用于查询串参数分隔
     */
    public static final String AMPERSAND = "&";

    /**
     * 问号，用于分隔 URL 路径与查询串
     */
    public static final String QUESTION_MARK = "?";

    /**
     * at 符号，用于分隔邮箱地址的用户名与域名
     */
    public static final String AT = "@";

    /**
     * 英文左圆括号
     */
    public static final String LEFT_PAREN = "(";

    /**
     * 英文右圆括号
     */
    public static final String RIGHT_PAREN = ")";

    /**
     * 中文全角左圆括号，用于识别中文说明文本中的补充说明
     */
    public static final String FULL_WIDTH_LEFT_PAREN = "（";

    /**
     * 换行符（LF）
     */
    public static final String NEWLINE = "\n";

    /**
     * 回车符（CR）
     */
    public static final String CARRIAGE_RETURN = "\r";

    /**
     * 回车换行符（CRLF），用于 CSV 等要求 CRLF 行尾的格式
     */
    public static final String CRLF = "\r\n";

    /**
     * 数字零的字符串形式
     */
    public static final String ZERO = "0";

    /**
     * 数字一的字符串形式，也用作只关心键是否存在的 Redis 标记值
     */
    public static final String ONE = "1";

    /**
     * 未知值的英文占位文本
     */
    public static final String UNKNOWN = "unknown";

    /**
     * 省略号
     */
    public static final String ELLIPSIS = "…";

    /**
     * 缺失字段的日志占位符 {@code -}，与分隔符 {@link #HYPHEN} 区分
     */
    public static final String PLACEHOLDER = "-";
}
