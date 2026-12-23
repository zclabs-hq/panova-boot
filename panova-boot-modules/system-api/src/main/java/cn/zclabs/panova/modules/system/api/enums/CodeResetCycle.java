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
import cn.zclabs.panova.common.util.DateTimeUtils;

import java.time.LocalDate;
import java.time.Year;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoField;
import java.time.temporal.IsoFields;
import java.time.temporal.TemporalField;
import java.util.Set;

/**
 * 流水重置周期，按完整日期而非显示格式计算，周使用 ISO 8601
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@ContractEnum(dict = true)
public enum CodeResetCycle {

    /**
     * 不重置
     */
    NONE,

    /**
     * 按日重置
     */
    DAY,

    /**
     * 按 ISO 8601 周重置，周一开始，年份取周所属年
     */
    WEEK,

    /**
     * 按月重置
     */
    MONTH,

    /**
     * 按年重置
     */
    YEAR;

    /**
     * 计算日期所属的周期值
     *
     * @param date 生成编号当天的日期
     * @return {@link String} 周期值，不重置时为空字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String periodValue(LocalDate date) {
        return switch (this) {
            case NONE -> Chars.EMPTY;
            case YEAR -> "%04d".formatted(date.getYear());
            case MONTH -> DateTimeUtils.COMPACT_YEAR_MONTH_FORMATTER.format(date);
            case WEEK ->
                "%04dW%02d".formatted(date.get(IsoFields.WEEK_BASED_YEAR), date.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR));
            case DAY -> DateTimeUtils.COMPACT_DATE_FORMATTER.format(date);
        };
    }

    /**
     * 判断周期值是否是本周期下真实存在的周期
     *
     * @param value 周期值
     * @return {@code boolean} 格式正确且日期存在时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean isValidPeriod(String value) {
        if (value == null) {
            return false;
        }
        try {
            return periodValue(firstDay(value)).equals(value);
        } catch (RuntimeException ex) {
            return false;
        }
    }

    /**
     * 取周期内的展示参考日期，周期包含 {@code today} 时取今天，否则取第一天
     *
     * @param value 已通过 {@link #isValidPeriod(String)} 的周期值
     * @param today 今天（Asia/Shanghai）
     * @return {@link LocalDate} 参考日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public LocalDate referenceDate(String value, LocalDate today) {
        if (this == NONE || periodValue(today).equals(value)) {
            return today;
        }
        return firstDay(value);
    }

    /**
     * 日期段合起来必须包含的日期字段
     *
     * @return {@link Set} 必须覆盖的日期字段，不重置时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Set<TemporalField> requiredFields() {
        return switch (this) {
            case NONE -> Set.of();
            case YEAR -> Set.of(ChronoField.YEAR);
            case MONTH -> Set.of(ChronoField.YEAR, ChronoField.MONTH_OF_YEAR);
            case WEEK -> Set.of(IsoFields.WEEK_BASED_YEAR, IsoFields.WEEK_OF_WEEK_BASED_YEAR);
            case DAY -> Set.of(ChronoField.YEAR, ChronoField.MONTH_OF_YEAR, ChronoField.DAY_OF_MONTH);
        };
    }

    /**
     * 还原周期第一天
     *
     * @param value 周期值
     * @return {@link LocalDate} 周期第一天
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private LocalDate firstDay(String value) {
        return switch (this) {
            case NONE -> LocalDate.EPOCH;
            case YEAR -> Year.of(Integer.parseInt(value)).atDay(1);
            case MONTH -> YearMonth.parse(value, DateTimeUtils.COMPACT_YEAR_MONTH_FORMATTER).atDay(1);
            case WEEK -> LocalDate.parse("%s-1".formatted(value.replace("W", "-W")), DateTimeFormatter.ISO_WEEK_DATE);
            case DAY -> LocalDate.parse(value, DateTimeUtils.COMPACT_DATE_FORMATTER);
        };
    }
}
