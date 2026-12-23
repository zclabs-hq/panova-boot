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

package cn.zclabs.panova.modules.system.domain.enums;

import java.time.LocalDate;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalField;
import java.util.Arrays;
import java.util.Collections;
import java.util.Optional;
import java.util.Set;

/**
 * 日期段允许的格式白名单，不接受任意格式串
 * <p>
 * 周格式固定取 ISO 8601 的周所属年和周序号，不用 {@code DateTimeFormatter} 的 {@code Y}、{@code w}，它们随 Locale 变化
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public enum CodeDateFormat {

    /**
     * 四位日历年，例如 2026
     */
    YYYY("yyyy", 4, ChronoField.YEAR),

    /**
     * 两位日历年，例如 26
     */
    YY("yy", 2, ChronoField.YEAR),

    /**
     * 两位月份，例如 10
     */
    MM("MM", 2, ChronoField.MONTH_OF_YEAR),

    /**
     * 两位日，例如 11
     */
    DD("dd", 2, ChronoField.DAY_OF_MONTH),

    /**
     * 四位年加两位月，例如 202610
     */
    YYYYMM("yyyyMM", 6, ChronoField.YEAR, ChronoField.MONTH_OF_YEAR),

    /**
     * 两位年加两位月，例如 2610
     */
    YYMM("yyMM", 4, ChronoField.YEAR, ChronoField.MONTH_OF_YEAR),

    /**
     * 四位年加月日，例如 20261011
     */
    YYYYMMDD("yyyyMMdd", 8, ChronoField.YEAR, ChronoField.MONTH_OF_YEAR, ChronoField.DAY_OF_MONTH),

    /**
     * 两位年加月日，例如 261011
     */
    YYMMDD("yyMMdd", 6, ChronoField.YEAR, ChronoField.MONTH_OF_YEAR, ChronoField.DAY_OF_MONTH),

    /**
     * ISO 周所属年四位，仅按周重置可用，例如 2026
     */
    WEEK_YEAR("WEEK_YEAR", 4, IsoFields.WEEK_BASED_YEAR),

    /**
     * ISO 周所属年两位，仅按周重置可用，例如 26
     */
    WEEK_YEAR2("WEEK_YEAR2", 2, IsoFields.WEEK_BASED_YEAR),

    /**
     * ISO 周序号两位，仅按周重置可用，例如 41
     */
    WEEK("WEEK", 2, IsoFields.WEEK_OF_WEEK_BASED_YEAR);

    /**
     * ISO 周相关字段，输出这些字段的格式只能按周重置
     */
    private static final Set<TemporalField> WEEK_FIELDS = Set.of(
        IsoFields.WEEK_BASED_YEAR,
        IsoFields.WEEK_OF_WEEK_BASED_YEAR);

    /**
     * 保存和接口使用的格式标识
     */
    private final String code;

    /**
     * 输出的固定字符数
     */
    private final int length;

    /**
     * 输出包含的日期字段
     */
    private final Set<TemporalField> fields;

    /**
     * 创建日期格式
     *
     * @param code   格式标识，同时是 Java 日期格式
     * @param length 输出长度
     * @param fields 输出包含的日期字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    CodeDateFormat(String code, int length, TemporalField... fields) {
        this.code = code;
        this.length = length;
        this.fields = Set.of(fields);
    }

    /**
     * 按格式标识查找
     *
     * @param code 格式标识，区分大小写，例如 yyyyMM、WEEK_YEAR
     * @return {@link Optional} 对应格式，不在白名单内时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public static Optional<CodeDateFormat> fromCode(String code) {
        return Arrays.stream(values()).filter(format -> format.code.equals(code)).findFirst();
    }

    /**
     * 格式标识
     *
     * @return {@link String} 格式标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String code() {
        return code;
    }

    /**
     * 输出的固定字符数
     *
     * @return {@code int} 字符数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public int length() {
        return length;
    }

    /**
     * 输出包含的日期字段
     *
     * @return {@link Set} 日期字段，日历年为 {@link ChronoField#YEAR}，周相关为 {@link IsoFields} 字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Set<TemporalField> fields() {
        return fields;
    }

    /**
     * 是否只能用于按周重置的规则
     *
     * @return {@code boolean} 输出周所属年或周序号时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean weekOnly() {
        return !Collections.disjoint(fields, WEEK_FIELDS);
    }

    /**
     * 按本格式输出日期
     *
     * @param date 生成编号当天的日期
     * @return {@link String} 固定长度的日期文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String format(LocalDate date) {
        return switch (this) {
            case YYYY -> "%04d".formatted(date.getYear());
            case YY -> "%02d".formatted(date.getYear() % 100);
            case MM -> "%02d".formatted(date.getMonthValue());
            case DD -> "%02d".formatted(date.getDayOfMonth());
            case YYYYMM -> "%04d%02d".formatted(date.getYear(), date.getMonthValue());
            case YYMM -> "%02d%02d".formatted(date.getYear() % 100, date.getMonthValue());
            case YYYYMMDD -> "%04d%02d%02d".formatted(date.getYear(), date.getMonthValue(), date.getDayOfMonth());
            case YYMMDD -> "%02d%02d%02d".formatted(date.getYear() % 100, date.getMonthValue(), date.getDayOfMonth());
            case WEEK_YEAR -> "%04d".formatted(date.get(IsoFields.WEEK_BASED_YEAR));
            case WEEK_YEAR2 -> "%02d".formatted(date.get(IsoFields.WEEK_BASED_YEAR) % 100);
            case WEEK -> "%02d".formatted(date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
        };
    }
}
