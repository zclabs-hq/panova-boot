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

import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlIdentifiers;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner.PartitionDefinition;
import org.apache.commons.lang3.ObjectUtils;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

/**
 * 构造日志分区 SQL，并核对数据库中的分区边界
 * 动态表名统一校验，时间边界统一使用 ISO-8601 格式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public final class LogPartitionSqlBuilder {

    /**
     * PostgreSQL 分区目录中的有界 RANGE 表达式
     */
    private static final Pattern RANGE_BOUND = Pattern.compile(
        "FOR VALUES FROM \\('([^']+)'\\) TO \\('([^']+)'\\)", Pattern.CASE_INSENSITIVE);

    /**
     * RANGE 文本 FROM 边界的正则组
     */
    private static final int RANGE_BOUND_FROM_GROUP = 1;

    /**
     * RANGE 文本 TO 边界的正则组
     */
    private static final int RANGE_BOUND_TO_GROUP = 2;

    /**
     * 省略分钟的时区偏移，例如 +08
     */
    private static final Pattern HOUR_ONLY_OFFSET = Pattern.compile(".*[+-]\\d{2}$");

    /**
     * 工具类，禁止实例化
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private LogPartitionSqlBuilder() {
    }

    /**
     * 按 UTC 汇总默认分区中实际有数据的周期，不按保留期过滤或补齐空白周期
     *
     * @param defaultPartition 默认分区名
     * @param granularity      分区粒度
     * @return {@link String} 按时间排序且去重的周期起点查询
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String defaultPartitionStartsSql(String defaultPartition, PartitionGranularity granularity) {
        requireValidName(defaultPartition);
        String unit = switch (granularity) {
            case DAY -> "day";
            case MONTH -> "month";
        };
        return """
            SELECT DISTINCT date_trunc('%s', recorded_at, 'UTC') AS partition_start
            FROM %s
            ORDER BY partition_start
            """.formatted(unit, defaultPartition);
    }

    /**
     * 统计默认分区行数
     *
     * @param defaultPartition 默认分区名
     * @return {@link String} 计数语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String countDefaultRowsSql(String defaultPartition) {
        requireValidName(defaultPartition);

        return "SELECT count(*) FROM %s".formatted(defaultPartition);
    }

    /**
     * 一次探测多个日志主表的默认分区是否存在任意记录，避免逐表扫描空默认分区
     *
     * @param parentTables 日志主表名集合
     * @return {@link String} 联合存在性探测语句
     * @throws IllegalArgumentException 主表集合为空，或任意主表/默认分区名非法时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String nonEmptyDefaultTablesSql(Collection<String> parentTables) {
        if (ObjectUtils.isEmpty(parentTables)) {
            throw new IllegalArgumentException("日志主表列表不能为空");
        }
        Set<String> uniqueParents = new LinkedHashSet<>();
        for (String parentTable : parentTables) {
            requireValidName(parentTable);
            uniqueParents.add(parentTable);
        }
        return uniqueParents.stream()
            .map(parentTable -> {
                String defaultPartition = LogPartitionPlanner.defaultPartitionName(parentTable);
                requireValidName(defaultPartition);
                return "SELECT '%s' AS parent_table WHERE EXISTS (SELECT 1 FROM %s LIMIT 1)"
                    .formatted(parentTable, defaultPartition);
            })
            .collect(Collectors.joining("\nUNION ALL\n"));
    }

    /**
     * 检查默认分区中是否存在目标区间的数据
     *
     * @param definition       分区定义
     * @param defaultPartition 默认分区名
     * @return {@link String} 存在性查询
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String overlappingDefaultRowsSql(PartitionDefinition definition, String defaultPartition) {
        requireValidName(defaultPartition);

        return "SELECT EXISTS (SELECT 1 FROM %s WHERE %s)"
            .formatted(defaultPartition, recordedAtRangeSql(definition));
    }

    /**
     * 只锁日志主表，不连带锁住已有日期分区
     *
     * @param parentTable 日志主表名
     * @return {@link String} 加锁语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String lockParentOnlySql(String parentTable) {
        requireValidName(parentTable);

        return "LOCK TABLE ONLY %s IN ACCESS EXCLUSIVE MODE".formatted(parentTable);
    }

    /**
     * 排他锁定默认分区，阻止搬迁期间直接写入
     *
     * @param defaultPartition 默认分区名
     * @return {@link String} 加锁语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String lockDefaultSql(String defaultPartition) {
        requireValidName(defaultPartition);

        return "LOCK TABLE %s IN ACCESS EXCLUSIVE MODE".formatted(defaultPartition);
    }

    /**
     * 创建指定范围的日期分区
     *
     * @param definition 分区定义
     * @return {@link String} 分区创建语句
     * @throws IllegalArgumentException 日志主表名或日期分区名非法
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String createPartitionSql(PartitionDefinition definition) {
        requireValidName(definition.parentTable());
        requireValidName(definition.partitionName());

        return "CREATE TABLE IF NOT EXISTS %s PARTITION OF %s %s"
            .formatted(definition.partitionName(), definition.parentTable(), partitionRangeSql(definition));
    }

    /**
     * 创建与主表同结构的独立表，接收默认分区的数据后再挂接
     *
     * @param definition 分区定义
     * @return {@link String} 建表语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String createStandaloneTableSql(PartitionDefinition definition) {
        requireValidName(definition.parentTable());
        requireValidName(definition.partitionName());

        return "CREATE TABLE %s (LIKE %s INCLUDING DEFAULTS INCLUDING CONSTRAINTS)"
            .formatted(definition.partitionName(), definition.parentTable());
    }

    /**
     * 用 {@code DELETE RETURNING} 将默认分区中的目标区间数据移入独立表
     *
     * @param definition       分区定义
     * @param defaultPartition 默认分区名
     * @return {@link String} 搬迁语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String moveDefaultRowsSql(PartitionDefinition definition, String defaultPartition) {
        requireValidName(definition.partitionName());
        requireValidName(defaultPartition);

        return """
            WITH moved AS (
            DELETE FROM %s WHERE %s
            RETURNING *
            )
            INSERT INTO %s SELECT * FROM moved
            """.formatted(defaultPartition, recordedAtRangeSql(definition), definition.partitionName());
    }

    /**
     * 将独立表按指定范围挂接到日志主表
     *
     * @param definition 分区定义
     * @return {@link String} 挂接语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String attachPartitionSql(PartitionDefinition definition) {
        requireValidName(definition.parentTable());
        requireValidName(definition.partitionName());

        return "ALTER TABLE %s ATTACH PARTITION %s %s"
            .formatted(definition.parentTable(), definition.partitionName(), partitionRangeSql(definition));
    }

    /**
     * 将日期分区从日志主表分离
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @return {@link String} 分区分离语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String detachPartitionSql(String parentTable, String partitionName) {
        requireValidName(parentTable);
        requireValidName(partitionName);

        return "ALTER TABLE %s DETACH PARTITION %s".formatted(parentTable, partitionName);
    }

    /**
     * 删除已分离的分区表
     *
     * @param partitionName 分区名称
     * @return {@link String} 分区删除语句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String dropPartitionSql(String partitionName) {
        requireValidName(partitionName);

        return "DROP TABLE IF EXISTS %s".formatted(partitionName);
    }

    /**
     * 比较数据库分区边界与规划区间，忽略时区表示差异
     *
     * @param boundExpr {@code pg_get_expr(relpartbound)} 文本
     * @param from      规划起点
     * @param to        规划终点
     * @return {@code boolean} 父子 RANGE 边界一致为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static boolean rangeBoundsMatch(String boundExpr, Instant from, Instant to) {
        if (boundExpr == null) {
            return false;
        }

        // 只读取有界 RANGE 的两个端点，DEFAULT 等其他表达式不会被视为匹配
        Matcher matcher = RANGE_BOUND.matcher(boundExpr.trim());
        if (!matcher.find()) {
            return false;
        }

        Instant boundFrom = parsePgTimestampTz(matcher.group(RANGE_BOUND_FROM_GROUP));
        Instant boundTo = parsePgTimestampTz(matcher.group(RANGE_BOUND_TO_GROUP));
        return boundFrom != null && boundTo != null && boundFrom.equals(from) && boundTo.equals(to);
    }

    /**
     * 检查表名，公开构造入口和分区查询共用相同约束
     *
     * @param name 表名或分区名
     * @throws IllegalArgumentException 名称不是合法小写标识符
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static void requireValidName(String name) {
        if (!SqlIdentifiers.isLowercaseIdentifier(name)) {
            throw new IllegalArgumentException("标识符不合法: %s".formatted(name));
        }
    }

    /**
     * 创建和挂接分区共用的左闭右开范围
     *
     * @param definition 分区定义
     * @return {@link String} 分区范围子句
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static String partitionRangeSql(PartitionDefinition definition) {
        return "FOR VALUES FROM ('%s') TO ('%s')"
            .formatted(formatBound(definition.from()), formatBound(definition.to()));
    }

    /**
     * 默认分区查询和搬迁共用的时间筛选条件
     *
     * @param definition 分区定义
     * @return {@link String} 左闭右开的 recorded_at 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static String recordedAtRangeSql(PartitionDefinition definition) {
        return "recorded_at >= '%s' AND recorded_at < '%s'"
            .formatted(formatBound(definition.from()), formatBound(definition.to()));
    }

    /**
     * 将 PostgreSQL 时间边界转换为时刻，无法解析时返回 null
     *
     * @param value 目录文本
     * @return {@link Instant} 时刻；无法解析时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static Instant parsePgTimestampTz(String value) {
        // PostgreSQL 可能使用空格分隔日期与时间，并省略时区偏移中的分钟
        String normalized = value.trim().replace(' ', 'T');
        if (HOUR_ONLY_OFFSET.matcher(normalized).matches()) {
            normalized = normalized + ":00";
        }

        try {
            return OffsetDateTime.parse(normalized).toInstant();
        } catch (DateTimeParseException ex) {
            // 保留 Instant 解析作为回退，两种格式都失败时拒绝匹配
            try {
                return Instant.parse(normalized);
            } catch (DateTimeParseException ignored) {
                return null;
            }
        }
    }

    /**
     * 将分区边界格式化为可嵌入 SQL 的 ISO-8601 文本
     *
     * @param bound 分区起点或终点
     * @return {@link String} ISO-8601 Instant 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private static String formatBound(Instant bound) {
        return DateTimeFormatter.ISO_INSTANT.format(bound);
    }
}
