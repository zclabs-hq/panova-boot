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

package cn.zclabs.panova.plugins.log.storage.postgres.partition;

import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import org.apache.commons.lang3.ObjectUtils;

import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Optional;
import java.util.stream.IntStream;

/**
 * 按 UTC 计算日志分区的名称、边界和保留期
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public final class LogPartitionPlanner {

    /**
     * 月分区日期后缀长度
     */
    private static final int MONTH_PARTITION_SUFFIX_LENGTH = DateTimeUtils.COMPACT_YEAR_MONTH_PATTERN.length();

    /**
     * 日分区日期后缀长度
     */
    private static final int DAY_PARTITION_SUFFIX_LENGTH = DateTimeUtils.COMPACT_DATE_PATTERN.length();

    /**
     * 默认分区名后缀
     */
    private static final String DEFAULT_SUFFIX = "_default";

    /**
     * 工具类，禁止实例化
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private LogPartitionPlanner() {
    }

    /**
     * 规划参考时刻所在的单个 UTC 日或月分区
     *
     * @param parentTable 日志主表名
     * @param granularity 分区粒度
     * @param instant     参考时刻
     * @return {@link PartitionDefinition} 所在周期的分区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static PartitionDefinition planPartition(String parentTable, PartitionGranularity granularity, Instant instant) {
        return buildPartitionDefinition(parentTable, granularity, periodStart(granularity, instant));
    }

    /**
     * 规划当前周期及提前量范围内的分区，区间左闭右开
     *
     * @param parentTable 日志主表名
     * @param granularity 分区粒度
     * @param now         参考时刻
     * @param aheadDays   日分区提前天数，不含当天
     * @param aheadMonths 月分区提前月数，不含当月
     * @return {@link List} 待创建分区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static List<PartitionDefinition> planPartitions(String parentTable, PartitionGranularity granularity, Instant now,
                                                           int aheadDays, int aheadMonths) {
        LocalDate currentStart = periodStart(granularity, now);
        ChronoUnit unit = periodUnit(granularity);
        int ahead = switch (granularity) {
            case MONTH -> aheadMonths;
            case DAY -> aheadDays;
        };

        return IntStream.rangeClosed(0, ahead)
            .mapToObj(offset -> buildPartitionDefinition(parentTable, granularity, currentStart.plus(offset, unit)))
            .toList();
    }

    /**
     * 计算最早保留周期的起点，保留数量包含当前周期，不受已有分区数量影响
     *
     * @param granularity    分区粒度
     * @param keepPartitions 保留周期数，必须为正
     * @param nowUtc         参考时刻
     * @return {@link Instant} 最早保留周期起点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static Instant calculateRetentionStart(PartitionGranularity granularity, int keepPartitions, Instant nowUtc) {
        if (keepPartitions < 1) {
            throw new IllegalArgumentException("保留分区数必须为正: %s".formatted(keepPartitions));
        }

        return periodStart(granularity, nowUtc)
            .minus(keepPartitions - 1L, periodUnit(granularity))
            .atStartOfDay(ZoneOffset.UTC)
            .toInstant();
    }

    /**
     * 生成 {@code {table}_default} 格式的默认分区名
     *
     * @param parentTable 日志主表名
     * @return {@link String} 默认分区名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String defaultPartitionName(String parentTable) {
        return parentTable + DEFAULT_SUFFIX;
    }

    /**
     * 按 UTC 起点生成分区名，日期后缀为 {@code yyyyMM} 或 {@code yyyyMMdd}
     *
     * @param parentTable   日志主表名
     * @param granularity   分区粒度
     * @param intervalStart 区间起点
     * @return {@link String} 日期分区名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String buildPartitionName(String parentTable, PartitionGranularity granularity, Instant intervalStart) {
        String suffix = partitionFormatter(granularity).format(intervalStart.atOffset(ZoneOffset.UTC));
        return "%s_%s".formatted(parentTable, suffix);
    }

    /**
     * 解析当前表的日期分区起点，默认分区或无效名称返回空结果
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @param granularity   分区粒度
     * @return {@link Optional} 区间起点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static Optional<Instant> parsePartitionStart(String parentTable, String partitionName,
                                                        PartitionGranularity granularity) {
        if (ObjectUtils.anyNull(parentTable, partitionName)) {
            return Optional.empty();
        }
        if (partitionName.endsWith(DEFAULT_SUFFIX)) {
            return Optional.empty();
        }

        String prefix = "%s_".formatted(parentTable);
        if (!partitionName.startsWith(prefix)) {
            return Optional.empty();
        }

        return parsePeriodStart(partitionName.substring(prefix.length()), granularity);
    }

    /**
     * 根据周期起始日期生成名称和左闭右开的时间区间
     *
     * @param parentTable 日志主表名
     * @param granularity 分区粒度
     * @param start       周期起始日期
     * @return {@link PartitionDefinition} 分区定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static PartitionDefinition buildPartitionDefinition(String parentTable, PartitionGranularity granularity,
                                                                LocalDate start) {
        Instant from = start.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant to = start.plus(1, periodUnit(granularity)).atStartOfDay(ZoneOffset.UTC).toInstant();
        return new PartitionDefinition(parentTable, buildPartitionName(parentTable, granularity, from), from, to);
    }

    /**
     * 取参考时刻所在 UTC 日或月的起始日期
     *
     * @param granularity 分区粒度
     * @param instant     参考时刻
     * @return {@link LocalDate} 周期起始日期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static LocalDate periodStart(PartitionGranularity granularity, Instant instant) {
        LocalDate date = instant.atOffset(ZoneOffset.UTC).toLocalDate();
        return switch (granularity) {
            case MONTH -> date.withDayOfMonth(1);
            case DAY -> date;
        };
    }

    /**
     * 分区周期对应的日期运算单位
     *
     * @param granularity 分区粒度
     * @return {@link ChronoUnit} 日或月
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static ChronoUnit periodUnit(PartitionGranularity granularity) {
        return switch (granularity) {
            case MONTH -> ChronoUnit.MONTHS;
            case DAY -> ChronoUnit.DAYS;
        };
    }

    /**
     * 分区日期后缀的格式，生成名称和解析名称共用
     *
     * @param granularity 分区粒度
     * @return {@link DateTimeFormatter} 日期格式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static DateTimeFormatter partitionFormatter(PartitionGranularity granularity) {
        return switch (granularity) {
            case MONTH -> DateTimeUtils.COMPACT_YEAR_MONTH_FORMATTER;
            case DAY -> DateTimeUtils.COMPACT_DATE_FORMATTER;
        };
    }

    /**
     * 解析日期后缀，要求长度与日期格式完全匹配
     *
     * @param suffix      分区名后缀
     * @param granularity 分区粒度
     * @return {@link Optional} UTC 周期起点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static Optional<Instant> parsePeriodStart(String suffix, PartitionGranularity granularity) {
        int length = switch (granularity) {
            case MONTH -> MONTH_PARTITION_SUFFIX_LENGTH;
            case DAY -> DAY_PARTITION_SUFFIX_LENGTH;
        };
        if (suffix.length() != length) {
            return Optional.empty();
        }

        DateTimeFormatter formatter = partitionFormatter(granularity);
        try {
            LocalDate start = switch (granularity) {
                case MONTH -> YearMonth.parse(suffix, formatter).atDay(1);
                case DAY -> LocalDate.parse(suffix, formatter);
            };
            // 解析器可能将 2 月 30 日修正为月末，重新格式化后核对，拒绝被修正的日期
            if (!formatter.format(start).equals(suffix)) {
                return Optional.empty();
            }
            return Optional.of(start.atStartOfDay(ZoneOffset.UTC).toInstant());
        } catch (DateTimeParseException ex) {
            return Optional.empty();
        }
    }

    /**
     * 分区定义，时间区间为 {@code [from, to)}
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @param from          区间起点（含）
     * @param to            区间终点（不含）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public record PartitionDefinition(String parentTable, String partitionName, Instant from, Instant to) {
    }
}
