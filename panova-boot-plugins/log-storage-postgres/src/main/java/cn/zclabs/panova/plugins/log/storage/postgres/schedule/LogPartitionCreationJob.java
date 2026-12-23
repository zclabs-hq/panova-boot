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

package cn.zclabs.panova.plugins.log.storage.postgres.schedule;

import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionManager;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.PostgresLogTableNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 预建五张日志表的分区，并按默认分区中的数据补建缺失周期
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Slf4j
@RequiredArgsConstructor
public class LogPartitionCreationJob {

    /**
     * 预建提前天数与月数，以及各表的分区粒度
     */
    private final PostgresLogStorageProperties properties;
    /**
     * 实际执行 CREATE PARTITION
     */
    private final LogPartitionManager logPartitionManager;

    /**
     * 由任务执行器扫描并调用
     * 按调度中心的触发补建分区；单表失败后继续处理其余日志表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaLogPartitionCreation")
    public void runScheduledCreation() {
        PanovaJobContext.log("日志分区补建开始");
        BackgroundIdentity.runAsPlatform("log-partition-maintainer", () -> {
            int failures = createMissingPartitionsAndCountFailures();
            PanovaJobContext.log("日志分区补建完成: 表数={}, 失败={}", LogType.values().length, failures);
            if (failures > 0) {
                PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.partition-creation-failed", failures));
                throw new IllegalStateException("日志分区补建失败 %d 张表".formatted(failures));
            }
        });
    }

    /**
     * 补齐当前及未来分区，再补偿默认分区中的数据，单表失败不影响其他表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public void createMissingPartitions() {
        createMissingPartitionsAndCountFailures();
    }

    /**
     * 启动初始化和定时任务共用补建逻辑
     *
     * @return {@code int} 补建失败的日志表数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private int createMissingPartitionsAndCountFailures() {
        // 整轮维护共用一个时间点，避免跨日或跨月时各表得到不同的分区计划
        Instant now = Instant.now();
        int aheadDays = properties.getPartition().getCreateAheadDays();
        int aheadMonths = properties.getPartition().getCreateAheadMonths();
        List<String> allParentTables = Arrays.stream(LogType.values()).map(PostgresLogTableNames::tableName).toList();

        // 先批量读取已有分区和有数据的默认分区；批量探测异常时退回单表查询，保持单表故障隔离
        Map<String, Set<String>> existingPartitionsByParent = loadExistingPartitions(allParentTables);
        Set<String> nonEmptyDefaultTables = loadNonEmptyDefaultTables(allParentTables);

        // 单表失败只影响该表，本轮继续维护其余日志表
        int failures = 0;
        for (LogType type : LogType.values()) {
            try {
                maintainTable(type, now, aheadDays, aheadMonths, existingPartitionsByParent, nonEmptyDefaultTables);
            } catch (RuntimeException ex) {
                log.error("日志表 {} 分区维护失败", PostgresLogTableNames.tableName(type), ex);
                PanovaJobContext.log("日志表 {} 分区补建失败: {}", PostgresLogTableNames.tableName(type), ex.getClass().getSimpleName());
                failures++;
            }
        }
        return failures;
    }

    /**
     * 批量加载各日志主表已挂接的子分区；失败时返回 {@code null} 以触发单表回退查询
     *
     * @param parentTables 日志主表名列表
     * @return {@link Map} 主表名到已有分区名集合的映射；批量查询失败时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private Map<String, Set<String>> loadExistingPartitions(List<String> parentTables) {
        try {
            return logPartitionManager.listPartitionNamesByParents(parentTables);
        } catch (RuntimeException ex) {
            log.warn("批量查询日志已有分区失败，回退按单表查询", ex);
            return null;
        }
    }

    /**
     * 一次探测哪些日志表的默认分区非空；失败时返回 {@code null} 以触发单表回退查询
     *
     * @param parentTables 日志主表名列表
     * @return {@link Set} 默认分区非空的主表名集合；探测失败时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private Set<String> loadNonEmptyDefaultTables(List<String> parentTables) {
        try {
            return logPartitionManager.findNonEmptyDefaultTables(parentTables);
        } catch (RuntimeException ex) {
            log.warn("批量探测默认分区数据失败，回退按单表检查", ex);
            return null;
        }
    }

    /**
     * 先预建当前及未来分区，再按默认分区中实际有数据的周期补建并搬迁
     *
     * @param type                       日志类型
     * @param now                        参考时刻
     * @param aheadDays                  日分区提前量
     * @param aheadMonths                月分区提前量
     * @param existingPartitionsByParent 预加载的主表已有分区映射，为空时按单表查询
     * @param nonEmptyDefaultTables      默认分区非空的主表集合，为空时按单表查询
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private void maintainTable(LogType type, Instant now, int aheadDays, int aheadMonths,
                               Map<String, Set<String>> existingPartitionsByParent,
                               Set<String> nonEmptyDefaultTables) {
        String parentTable = PostgresLogTableNames.tableName(type);
        PartitionGranularity granularity = properties.getTables().settingsOf(type).getPartition();
        Set<String> existingPartitionNames = existingPartitionsByParent != null
            ? existingPartitionsByParent.getOrDefault(parentTable, Set.of())
            : logPartitionManager.listPartitionNames(parentTable);

        // 1. 优先预建当前及未来分区，缺失分区在创建前加锁复查
        LogPartitionPlanner.planPartitions(parentTable, granularity, now, aheadDays, aheadMonths).stream()
            .filter(definition -> !existingPartitionNames.contains(definition.partitionName()))
            .forEach(logPartitionManager::createPartition);

        // 2. 批量探测已确认默认分区为空时直接跳过，避免无意义的默认分区扫描与 COUNT(*)
        if (nonEmptyDefaultTables != null && !nonEmptyDefaultTables.contains(parentTable)) {
            return;
        }

        // 3. 只补偿有数据的周期，过期数据先归入分区，再由清理任务处理
        List<Instant> defaultStarts = logPartitionManager.listDefaultPartitionStarts(parentTable, granularity);
        if (defaultStarts.isEmpty()) {
            return;
        }
        for (Instant start : defaultStarts) {
            var definition = LogPartitionPlanner.planPartition(parentTable, granularity, start);
            logPartitionManager.createPartition(definition);
        }
        log.info("日志表 {} 默认分区补偿完成，处理周期 {} 个", parentTable, defaultStarts.size());

        // 4. 并发写入的新周期可能未包含在本轮查询中，留待下次补偿
        warnIfDefaultHasRows(parentTable);
    }

    /**
     * 补偿后默认分区仍有记录时告警，后续补建继续重试
     *
     * @param parentTable 日志主表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private void warnIfDefaultHasRows(String parentTable) {
        try {
            long rows = logPartitionManager.countDefaultRows(parentTable);
            if (rows > 0) {
                log.warn("日志表 {} 补偿后默认分区仍有 {} 行，将在下次分区补建时重试", parentTable, rows);
            }
        } catch (RuntimeException ex) {
            log.warn("统计日志表 {} 默认分区行数失败", parentTable, ex);
        }
    }
}
