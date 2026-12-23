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

import com.google.common.primitives.Ints;
import org.apache.commons.lang3.ObjectUtils;

import java.time.*;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.IntStream;

/**
 * 时间工具类，统一维护日期时间格式常量与常用格式化能力
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public final class DateTimeUtils {

    /**
     * 默认日期格式：年-月-日
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String DEFAULT_DATE_PATTERN = "yyyy-MM-dd";

    /**
     * 默认时间格式：时:分:秒
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String DEFAULT_TIME_PATTERN = "HH:mm:ss";

    /**
     * 默认日期时间格式：年-月-日 时:分:秒
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String DEFAULT_DATE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";

    /**
     * 紧凑日期时间格式（含毫秒），适用于编号前缀等需要排序的场景
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String COMPACT_DATE_TIME_MS_PATTERN = "yyyyMMddHHmmssSSS";

    /**
     * 默认日期格式化器
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final DateTimeFormatter DEFAULT_DATE_FORMATTER = DateTimeFormatter.ofPattern(DEFAULT_DATE_PATTERN);

    /**
     * 默认时间格式化器
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final DateTimeFormatter DEFAULT_TIME_FORMATTER = DateTimeFormatter.ofPattern(DEFAULT_TIME_PATTERN);

    /**
     * 默认日期时间格式化器
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final DateTimeFormatter DEFAULT_DATE_TIME_FORMATTER = DateTimeFormatter.ofPattern(DEFAULT_DATE_TIME_PATTERN);

    /**
     * 紧凑日期时间格式化器（含毫秒），用于生成可排序的编号前缀
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final DateTimeFormatter COMPACT_DATE_TIME_MS_FORMATTER = DateTimeFormatter.ofPattern(COMPACT_DATE_TIME_MS_PATTERN);

    /**
     * 不带分隔符的年月格式
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String COMPACT_YEAR_MONTH_PATTERN = "yyyyMM";

    /**
     * 不带分隔符的年月格式化器，时区由调用方指定，解析沿用默认规则
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final DateTimeFormatter COMPACT_YEAR_MONTH_FORMATTER = DateTimeFormatter.ofPattern(COMPACT_YEAR_MONTH_PATTERN);

    /**
     * 不带分隔符的日期格式
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final String COMPACT_DATE_PATTERN = "yyyyMMdd";

    /**
     * 不带分隔符的日期格式化器，时区由调用方指定，解析沿用默认规则
     *
     * @since 1.0.0 - 2026-01-10
     */
    public static final DateTimeFormatter COMPACT_DATE_FORMATTER = DateTimeFormatter.ofPattern(COMPACT_DATE_PATTERN);

    private DateTimeUtils() {
    }

    /**
     * 获取当前本地时间
     *
     * @return {@link LocalDateTime} 当前时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDateTime now() {
        return LocalDateTime.now();
    }

    /**
     * 获取今天日期
     *
     * @return {@link LocalDate} 今天日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDate today() {
        return LocalDate.now();
    }

    /**
     * 获取指定日期的开始时间（00:00:00）
     *
     * @param date 日期
     * @return {@link LocalDateTime} 开始时间；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDateTime startOfDay(LocalDate date) {
        return date == null ? null : date.atStartOfDay();
    }

    /**
     * 获取日期最后一微秒
     *
     * @param date 日期
     * @return {@link LocalDateTime} 结束时间；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDateTime endOfDay(LocalDate date) {
        return date == null ? null : date.atTime(LocalTime.MAX.truncatedTo(ChronoUnit.MICROS));
    }

    /**
     * 使用默认格式格式化时间
     *
     * @param value 时间值
     * @return {@link String} 格式化后的文本；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String format(LocalDateTime value) {
        return value == null ? null : value.format(DEFAULT_DATE_TIME_FORMATTER);
    }

    /**
     * 使用指定格式格式化时间
     *
     * @param value     时间值
     * @param formatter 格式化器
     * @return {@link String} 格式化后的文本；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String format(LocalDateTime value, DateTimeFormatter formatter) {
        return value == null ? null : value.format(ObjectUtils.getIfNull(formatter, DEFAULT_DATE_TIME_FORMATTER));
    }

    /**
     * 使用默认格式格式化日期
     *
     * @param value 日期值
     * @return {@link String} 格式化后的文本；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String format(LocalDate value) {
        return value == null ? null : value.format(DEFAULT_DATE_FORMATTER);
    }

    /**
     * 使用默认格式格式化时间（仅时分秒）
     *
     * @param value 时间值
     * @return {@link String} 格式化后的文本；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static String format(LocalTime value) {
        return value == null ? null : value.format(DEFAULT_TIME_FORMATTER);
    }

    /**
     * 使用默认格式解析时间文本
     *
     * @param value 时间文本
     * @return {@link LocalDateTime} 解析后的时间；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDateTime parseDateTime(String value) {
        return value == null ? null : LocalDateTime.parse(value, DEFAULT_DATE_TIME_FORMATTER);
    }

    /**
     * 使用默认格式解析日期文本
     *
     * @param value 日期文本
     * @return {@link LocalDate} 解析后的日期；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDate parseDate(String value) {
        return value == null ? null : LocalDate.parse(value, DEFAULT_DATE_FORMATTER);
    }

    /**
     * 使用默认格式解析时间文本（仅时分秒）
     *
     * @param value 时间文本
     * @return {@link LocalTime} 解析后的时间；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalTime parseTime(String value) {
        return value == null ? null : LocalTime.parse(value, DEFAULT_TIME_FORMATTER);
    }

    /**
     * LocalDateTime 转时间戳（毫秒）
     *
     * @param value  时间值
     * @param zoneId 时区
     * @return {@link Long} 时间戳（毫秒）；当值为 null 时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static Long toEpochMilli(LocalDateTime value, ZoneId zoneId) {
        return value == null ? null : value.atZone(zoneOrSystemDefault(zoneId)).toInstant().toEpochMilli();
    }

    /**
     * 时间戳（毫秒）转 LocalDateTime
     *
     * @param epochMilli 时间戳（毫秒）
     * @param zoneId     时区
     * @return {@link LocalDateTime} 时间值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static LocalDateTime fromEpochMilli(long epochMilli, ZoneId zoneId) {
        return LocalDateTime.ofInstant(Instant.ofEpochMilli(epochMilli), zoneOrSystemDefault(zoneId));
    }

    /**
     * 计算日志耗时，超过整型毫秒上限时返回上限值
     *
     * @param startedAt 开始时刻
     * @param endedAt   结束时刻，早于开始时保留负耗时
     * @return {@code int} 耗时毫秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static int elapsedMillisAsInt(Instant startedAt, Instant endedAt) {
        return Ints.saturatedCast(Duration.between(startedAt, endedAt).toMillis());
    }

    /**
     * 将本地日期时间转换成确定时刻，未指定时区时沿用服务器默认时区
     *
     * @param value  本地日期时间，可为空
     * @param zoneId 时区，可为空
     * @return {@link Instant} 转换结果，输入为空时返回空值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static Instant toInstant(LocalDateTime value, ZoneId zoneId) {
        return value == null ? null : value.atZone(zoneOrSystemDefault(zoneId)).toInstant();
    }

    /**
     * 从起始日期起按自然日顺序生成连续多天的映射序列
     *
     * @param startDate 起始日期（含）
     * @param days      连续天数，小于等于 0 时返回空列表
     * @param mapper    单日映射函数，入参为当天的 {@link LocalDate}
     * @param <T>       序列元素类型
     * @return {@link List} 不可变日序列列表；起始日期为空或天数非正时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static <T> List<T> fillDailySeries(LocalDate startDate, int days, Function<LocalDate, T> mapper) {
        if (startDate == null || days <= 0) {
            return List.of();
        }
        Objects.requireNonNull(mapper, "mapper");
        return IntStream.range(0, days)
            .mapToObj(i -> mapper.apply(startDate.plusDays(i)))
            .toList();
    }

    /**
     * 显式时区优先，未提供时使用 JVM 默认时区
     *
     * @param zoneId 调用方时区，可为空
     * @return {@link ZoneId} 本次转换使用的时区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    private static ZoneId zoneOrSystemDefault(ZoneId zoneId) {
        return ObjectUtils.getIfNull(zoneId, ZoneId.systemDefault());
    }
}
