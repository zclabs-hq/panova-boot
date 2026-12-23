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
import cn.zclabs.panova.common.time.TimeZones;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;

import java.math.BigDecimal;
import java.time.*;
import java.util.List;
import java.util.stream.Collectors;

/**
 * CSV 值格式化与单元格安全转义工具类，防御公式注入并按 RFC 4180 处理引号与换行
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public final class CsvUtils {

    /**
     * 可能使电子表格将文本识别为公式的首字符
     */
    private static final String FORMULA_PREFIXES = "=+-@\t\r";

    /**
     * CSV 用两个连续的双引号表示一个双引号
     */
    private static final String ESCAPED_DOUBLE_QUOTE = Chars.DOUBLE_QUOTE + Chars.DOUBLE_QUOTE;

    private CsvUtils() {
    }

    /**
     * 将单元格原始值格式化为文本，统一日期时间与高精度数字输出格式
     *
     * @param value 单元格值，允许为空
     * @return {@link String} 格式化后的文本（空值返回空串）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String formatValue(Object value) {
        return switch (value) {
            case null -> Chars.EMPTY;
            case LocalDateTime dateTime -> DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER.format(dateTime);
            case LocalDate date -> DateTimeUtils.DEFAULT_DATE_FORMATTER.format(date);
            case LocalTime time -> DateTimeUtils.DEFAULT_TIME_FORMATTER.format(time);
            case ZonedDateTime zonedDateTime ->
                DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER.format(zonedDateTime.withZoneSameInstant(TimeZones.DEFAULT_ZONE));
            case OffsetDateTime offsetDateTime ->
                DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER.format(offsetDateTime.atZoneSameInstant(TimeZones.DEFAULT_ZONE));
            case Instant instant ->
                DateTimeUtils.DEFAULT_DATE_TIME_FORMATTER.format(instant.atZone(TimeZones.DEFAULT_ZONE));
            case BigDecimal decimal -> decimal.toPlainString();
            default -> String.valueOf(value);
        };
    }

    /**
     * 格式化并转义单元格内容，保留负数的负号，不按公式处理
     *
     * @param value 单元格值，允许为空
     * @return {@link String} 安全转义后的 CSV 单元格文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String escapeCell(Object value) {
        if (value == null) {
            return Chars.EMPTY;
        }
        String formatted = formatValue(value);
        if (value instanceof Number) {
            return quoteIfNeeded(formatted);
        }
        return escapeCell(formatted);
    }

    /**
     * 转义可能被识别为公式的文本，必要时用双引号包裹
     *
     * @param text 单元格文本，允许为空
     * @return {@link String} 安全转义后的 CSV 单元格文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String escapeCell(String text) {
        if (StringUtils.isEmpty(text)) {
            return Chars.EMPTY;
        }
        String safe = FORMULA_PREFIXES.indexOf(text.charAt(0)) >= 0
            ? Chars.SINGLE_QUOTE + text
            : text;
        return quoteIfNeeded(safe);
    }

    /**
     * 格式化一行中的各个单元格，用逗号拼成 CSV 记录
     *
     * @param cells 单元格值集合，允许为空
     * @return {@link String} 逗号分隔的一行 CSV 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String joinRow(List<?> cells) {
        if (ObjectUtils.isEmpty(cells)) {
            return Chars.EMPTY;
        }
        return cells.stream()
            .map(CsvUtils::escapeCell)
            .collect(Collectors.joining(Chars.COMMA));
    }

    /**
     * 文本含逗号、双引号或换行符时，用双引号包裹，并将内部的双引号写成两个
     *
     * @param text 待检查文本
     * @return {@link String} 转义后的文本，必要时用双引号包裹
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    private static String quoteIfNeeded(String text) {
        if (!Strings.CS.containsAny(text, Chars.COMMA, Chars.DOUBLE_QUOTE, "\n", "\r")) {
            return text;
        }
        return Chars.DOUBLE_QUOTE
            + Strings.CS.replace(text, Chars.DOUBLE_QUOTE, ESCAPED_DOUBLE_QUOTE)
            + Chars.DOUBLE_QUOTE;
    }
}
