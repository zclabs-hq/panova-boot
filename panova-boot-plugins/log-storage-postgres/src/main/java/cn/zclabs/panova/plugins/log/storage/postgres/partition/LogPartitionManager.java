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

import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner.PartitionDefinition;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionException;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.Duration;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.util.*;

/**
 * 查询、创建和删除日志分区，并搬迁默认分区中的数据
 * 每次维护使用独立事务和锁超时，连接及事务由 Spring 管理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@RequiredArgsConstructor
public class LogPartitionManager {

    /**
     * 默认等锁时间
     */
    static final Duration DEFAULT_LOCK_TIMEOUT = Duration.ofSeconds(5);

    /**
     * PostgreSQL 中零毫秒表示不限时，正超时至少保留一毫秒
     */
    private static final long MIN_LOCK_TIMEOUT_MILLIS = 1L;

    /**
     * 查询已挂接的子分区，同名独立表不算
     */
    private static final String EXISTING_PARTITIONS_SQL = """
        SELECT c.relname
        FROM pg_inherits i
        JOIN pg_class c ON c.oid = i.inhrelid
        WHERE i.inhparent = to_regclass(:parent)
        """;

    /**
     * 批量查询多个日志主表下已挂接的子分区，同名独立表不算
     */
    private static final String EXISTING_PARTITIONS_BY_PARENTS_SQL = """
        SELECT p.relname AS parent_name, c.relname AS child_name
        FROM pg_inherits i
        JOIN pg_class p ON p.oid = i.inhparent
        JOIN pg_class c ON c.oid = i.inhrelid
        WHERE p.relname IN (:parents)
          AND p.oid = to_regclass(p.relname)
        """;

    /**
     * 设置当前事务的锁超时
     */
    private static final String SET_LOCK_TIMEOUT_SQL = "SELECT set_config('lock_timeout', :timeout, true)";

    /**
     * 查询指定子分区在当前主表下的边界
     */
    private static final String PARTITION_BOUND_SQL = """
        SELECT pg_get_expr(c.relpartbound, c.oid)
        FROM pg_inherits i
        JOIN pg_class c ON c.oid = i.inhrelid
        WHERE i.inhparent = to_regclass(:parent)
          AND c.relname = :child
        """;

    /**
     * 检查当前搜索路径下是否已有同名关系
     */
    private static final String RELATION_EXISTS_SQL = "SELECT to_regclass(:name) IS NOT NULL";

    /**
     * 执行分区 DDL 与查询，绑定当前搜索路径
     */
    private final JdbcClient jdbcClient;
    /**
     * 为分区维护提供带锁超时的事务
     */
    private final PlatformTransactionManager transactionManager;

    /**
     * 按当前搜索路径定位日志主表并列出已登记分区，避免混入其他 schema 下同名表的分区
     *
     * @param parentTable 日志主表名，如 {@code log_api}
     * @return {@link Set} 已登记日期分区名，如 {@code log_api_20260916}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public Set<String> listPartitionNames(String parentTable) {
        LogPartitionSqlBuilder.requireValidName(parentTable);

        return Set.copyOf(jdbcClient.sql(EXISTING_PARTITIONS_SQL)
            .param("parent", parentTable)
            .query(String.class)
            .list());
    }

    /**
     * 按当前搜索路径批量列出多个日志主表下已登记的子分区，并按主表名分组
     *
     * @param parentTables 日志主表名集合
     * @return {@link Map} 主表名到已登记子分区名集合的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public Map<String, Set<String>> listPartitionNamesByParents(Collection<String> parentTables) {
        if (ObjectUtils.isEmpty(parentTables)) {
            return Map.of();
        }
        Set<String> uniqueParents = new LinkedHashSet<>();
        for (String parentTable : parentTables) {
            LogPartitionSqlBuilder.requireValidName(parentTable);
            uniqueParents.add(parentTable);
        }

        Map<String, Set<String>> grouped = new LinkedHashMap<>();
        for (String parent : uniqueParents) {
            grouped.put(parent, new LinkedHashSet<>());
        }
        List<Map.Entry<String, String>> rows = jdbcClient.sql(EXISTING_PARTITIONS_BY_PARENTS_SQL)
            .param("parents", List.copyOf(uniqueParents))
            .query((resultSet, _) -> Map.entry(
                resultSet.getString("parent_name"),
                resultSet.getString("child_name")))
            .list();
        for (Map.Entry<String, String> row : rows) {
            grouped.computeIfAbsent(row.getKey(), _ -> new LinkedHashSet<>()).add(row.getValue());
        }

        Map<String, Set<String>> result = new LinkedHashMap<>();
        grouped.forEach((parent, children) -> result.put(parent, Set.copyOf(children)));
        return Map.copyOf(result);
    }

    /**
     * 一次探测多个日志主表的默认分区是否存在任意记录
     *
     * @param parentTables 日志主表名集合
     * @return {@link Set} 默认分区非空的主表名集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public Set<String> findNonEmptyDefaultTables(Collection<String> parentTables) {
        if (ObjectUtils.isEmpty(parentTables)) {
            return Set.of();
        }
        String sql = LogPartitionSqlBuilder.nonEmptyDefaultTablesSql(parentTables);
        //noinspection SqlSourceToSinkFlow
        return Set.copyOf(jdbcClient.sql(sql)
            .query(String.class)
            .list());
    }

    /**
     * 查询默认分区中实际有数据的 UTC 周期，过期数据也先归入对应分区
     *
     * @param parentTable 日志主表名
     * @param granularity 分区粒度
     * @return {@link List} 按时间排序且去重的周期起点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public List<Instant> listDefaultPartitionStarts(String parentTable, PartitionGranularity granularity) {
        String defaultPartition = LogPartitionPlanner.defaultPartitionName(parentTable);
        //noinspection SqlSourceToSinkFlow
        return jdbcClient.sql(LogPartitionSqlBuilder.defaultPartitionStartsSql(defaultPartition, granularity))
            .query((resultSet, _) -> resultSet.getObject("partition_start", OffsetDateTime.class).toInstant())
            .list();
    }

    /**
     * 默认分区行数，非零说明有范围外写入尚未搬迁
     *
     * @param parentTable 日志主表名
     * @return {@code long} 行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public long countDefaultRows(String parentTable) {
        String defaultPartition = LogPartitionPlanner.defaultPartitionName(parentTable);
        //noinspection SqlSourceToSinkFlow
        return jdbcClient.sql(LogPartitionSqlBuilder.countDefaultRowsSql(defaultPartition))
            .query(Long.class)
            .single();
    }

    /**
     * 使用默认锁超时创建分区，已挂接且边界一致时跳过
     *
     * @param definition 分区规格
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public void createPartition(PartitionDefinition definition) {
        createPartition(definition, DEFAULT_LOCK_TIMEOUT);
    }

    /**
     * 创建分区并搬迁默认分区中的对应数据，拒绝同名独立表或边界冲突
     * 空值或非正超时回落到默认值，正超时不足一毫秒时按一毫秒执行
     *
     * @param definition  分区规格
     * @param lockTimeout 锁超时
     * @throws IllegalStateException 语句执行、状态不一致或事务处理失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public void createPartition(PartitionDefinition definition, Duration lockTimeout) {
        // 1. 进入事务前校验所有表名
        LogPartitionSqlBuilder.requireValidName(definition.parentTable());
        LogPartitionSqlBuilder.requireValidName(definition.partitionName());
        String defaultPartition = LogPartitionPlanner.defaultPartitionName(definition.parentTable());
        LogPartitionSqlBuilder.requireValidName(defaultPartition);
        executeMaintenance(lockTimeout,
            "创建或挂接分区失败: %s.%s".formatted(definition.parentTable(), definition.partitionName()),
            () -> {
                // 2. 加锁后复查挂接状态，处理多实例并发补建
                lockParentThenDefault(definition.parentTable(), defaultPartition);
                Optional<String> bound = lookupPartitionBound(definition.parentTable(), definition.partitionName());
                if (bound.isPresent()
                    && LogPartitionSqlBuilder.rangeBoundsMatch(bound.get(), definition.from(), definition.to())) {
                    return;
                }

                if (bound.isPresent() || relationExists(definition.partitionName())) {
                    throw new IllegalStateException("分区状态不一致，拒绝自动挂接: %s.%s"
                        .formatted(definition.parentTable(), definition.partitionName()));
                }

                // 3. 有对应数据时先搬迁再挂接，否则直接创建分区
                if (hasOverlappingDefaultRows(definition, defaultPartition)) {
                    attachAfterMovingDefaultRows(definition, defaultPartition);
                    return;
                }

                //noinspection SqlSourceToSinkFlow
                jdbcClient.sql(LogPartitionSqlBuilder.createPartitionSql(definition)).update();
            });
    }

    /**
     * 使用默认锁超时分离并删除分区
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @throws IllegalStateException 语句执行或事务处理失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public void removePartition(String parentTable, String partitionName) {
        removePartition(parentTable, partitionName, DEFAULT_LOCK_TIMEOUT);
    }

    /**
     * 在同一事务中分离并删除分区
     * 空值或非正超时回落到默认值，正超时不足一毫秒时按一毫秒执行
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @param lockTimeout   锁超时
     * @throws IllegalStateException 语句执行或事务处理失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    public void removePartition(String parentTable, String partitionName, Duration lockTimeout) {
        LogPartitionSqlBuilder.requireValidName(parentTable);
        LogPartitionSqlBuilder.requireValidName(partitionName);

        executeMaintenance(lockTimeout, "拆分分区失败: %s.%s".formatted(parentTable, partitionName),
            () -> {
                // 存在默认分区时不使用 DETACH CONCURRENTLY，分离和删除在同一事务中完成
                //noinspection SqlSourceToSinkFlow
                jdbcClient.sql(LogPartitionSqlBuilder.detachPartitionSql(parentTable, partitionName)).update();
                //noinspection SqlSourceToSinkFlow
                jdbcClient.sql(LogPartitionSqlBuilder.dropPartitionSql(partitionName)).update();
            });
    }

    /**
     * 在已持锁的事务中建表、搬迁并挂接，任一步失败均回滚
     *
     * @param definition       分区规格
     * @param defaultPartition 默认分区名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private void attachAfterMovingDefaultRows(PartitionDefinition definition, String defaultPartition) {
        // 1. 先建独立表，搬空目标区间后才能挂接
        jdbcClient.sql(LogPartitionSqlBuilder.createStandaloneTableSql(definition)).update();

        // 2. 删除结果直接作为插入来源，保证搬迁的是同一批记录
        jdbcClient.sql(LogPartitionSqlBuilder.moveDefaultRowsSql(definition, defaultPartition)).update();

        // 3. 挂接后，新写入由主表路由到该分区
        jdbcClient.sql(LogPartitionSqlBuilder.attachPartitionSql(definition)).update();
    }

    /**
     * 在独立事务中设置锁超时并执行维护，不加入调用方事务
     * 语句失败时回滚；提交失败时保留异常，不能假定已经回滚
     *
     * @param lockTimeout    锁超时
     * @param failureMessage 数据库或事务异常的说明
     * @param action         分区维护操作
     * @throws IllegalStateException 数据库或事务处理失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private void executeMaintenance(Duration lockTimeout, String failureMessage, Runnable action) {
        long timeoutMillis = toLockTimeoutMillis(lockTimeout);
        TransactionTemplate transaction = new TransactionTemplate(transactionManager);
        transaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        try {
            transaction.executeWithoutResult(_ -> {
                applyLockTimeout(timeoutMillis);
                action.run();
            });
        } catch (DataAccessException | TransactionException ex) {
            throw new IllegalStateException(failureMessage, ex);
        }
    }

    /**
     * 事务级 lock_timeout，只影响当前事务
     *
     * @param timeoutMillis 正毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private void applyLockTimeout(long timeoutMillis) {
        jdbcClient.sql(SET_LOCK_TIMEOUT_SQL)
            .param("timeout", "%dms".formatted(timeoutMillis))
            .query(String.class)
            .single();
    }

    /**
     * 先锁日志主表 ONLY，再锁 DEFAULT 分区，避免写锁与 {@code ATTACH} 锁升级死锁
     *
     * @param parentTable      日志主表名
     * @param defaultPartition DEFAULT 分区名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private void lockParentThenDefault(String parentTable, String defaultPartition) {
        jdbcClient.sql(LogPartitionSqlBuilder.lockParentOnlySql(parentTable)).update();
        jdbcClient.sql(LogPartitionSqlBuilder.lockDefaultSql(defaultPartition)).update();
    }

    /**
     * 当前搜索路径是否已有同名关系
     *
     * @param name 关系名
     * @return {@code boolean} 已存在为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private boolean relationExists(String name) {
        return jdbcClient.sql(RELATION_EXISTS_SQL)
            .param("name", name)
            .query(Boolean.class)
            .single();
    }

    /**
     * 读当前日志主表下该子表的分区边界，尚未登记为该主表分区时为空
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @return {@link Optional} 边界文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private Optional<String> lookupPartitionBound(String parentTable, String partitionName) {
        List<String> bounds = jdbcClient.sql(PARTITION_BOUND_SQL)
            .param("parent", parentTable)
            .param("child", partitionName)
            .query(String.class)
            .list();
        return bounds.isEmpty() ? Optional.empty() : Optional.of(bounds.getFirst());
    }

    /**
     * 加锁后默认分区是否仍有目标区间行
     *
     * @param definition       分区规格
     * @param defaultPartition 默认分区
     * @return {@code boolean} 需要搬迁为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private boolean hasOverlappingDefaultRows(PartitionDefinition definition, String defaultPartition) {
        return jdbcClient.sql(LogPartitionSqlBuilder.overlappingDefaultRowsSql(definition, defaultPartition))
            .query(Boolean.class)
            .single();
    }

    /**
     * 规范锁超时，正数不足一毫秒时向上保留为一毫秒
     *
     * @param requested 调用方给定的超时，可为空
     * @return {@code long} 正毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    private static long toLockTimeoutMillis(Duration requested) {
        // 空值或非正值回落到默认超时，避免意外变成无限等待
        Duration timeout = ObjectUtils.getIfNull(requested, DEFAULT_LOCK_TIMEOUT);
        if (timeout.isNegative() || timeout.isZero()) {
            return DEFAULT_LOCK_TIMEOUT.toMillis();
        }

        return Math.max(MIN_LOCK_TIMEOUT_MILLIS, timeout.toMillis());
    }
}
