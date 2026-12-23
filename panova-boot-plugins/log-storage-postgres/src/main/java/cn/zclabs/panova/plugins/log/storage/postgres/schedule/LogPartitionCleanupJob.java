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
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties.TableSettings;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionManager;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.PostgresLogTableNames;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.Set;

/**
 * 按各日志表的保留期清理过期分区，默认分区不参与
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Slf4j
@RequiredArgsConstructor
public class LogPartitionCleanupJob {

    /**
     * 分离并删除过期分区；保留数为 0 时不删
     */
    private final LogPartitionManager logPartitionManager;
    /**
     * 各表的保留周期，用于 calculateRetentionStart
     */
    private final PostgresLogStorageProperties properties;

    /**
     * 由任务执行器扫描并调用
     * 按调度中心的触发清理过期分区；单表失败后继续处理其余日志表
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @SuppressWarnings("unused")
    @PanovaJob("panovaLogPartitionCleanup")
    public void runScheduledCleanup() {
        PanovaJobContext.log("日志分区清理开始");
        BackgroundIdentity.runAsPlatform("log-retention-reaper", () -> {
            int failures = removeExpiredPartitionsAndCountFailures(Instant.now());
            PanovaJobContext.log("日志分区清理完成: 表数={}, 失败={}", LogType.values().length, failures);
            if (failures > 0) {
                PanovaJobContext.handleFail(I18nUtils.getLogMessage("job.result.partition-cleanup-failed", failures));
                throw new IllegalStateException("日志分区清理失败 %d 张表".formatted(failures));
            }
        });
    }

    /**
     * 按当前 UTC 时刻清理过期分区
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public void removeExpiredPartitions() {
        removeExpiredPartitions(Instant.now());
    }

    /**
     * 按给定 UTC 时刻计算保留期，便于测试固定时间边界
     *
     * @param nowUtc 参考时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public void removeExpiredPartitions(Instant nowUtc) {
        removeExpiredPartitionsAndCountFailures(nowUtc);
    }

    /**
     * 清理各日志表并统计失败数，供调度中心判断本轮结果
     *
     * @param nowUtc 参考时刻
     * @return {@code int} 清理失败的日志表数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private int removeExpiredPartitionsAndCountFailures(Instant nowUtc) {
        // 单表失败保留异常日志并继续其他表，避免一张表阻塞整轮保留期维护
        int failures = 0;
        for (LogType type : LogType.values()) {
            try {
                removeExpiredTablePartitions(type, nowUtc);
            } catch (RuntimeException ex) {
                log.error("日志表 {} 保留期清理失败", PostgresLogTableNames.tableName(type), ex);
                PanovaJobContext.log("日志表 {} 分区清理失败: {}", PostgresLogTableNames.tableName(type), ex.getClass().getSimpleName());
                failures++;
            }
        }
        return failures;
    }

    /**
     * 清理上界不晚于保留截止点的分区，保留 {@code _default} 分区
     *
     * @param type   日志类型
     * @param nowUtc 参考时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private void removeExpiredTablePartitions(LogType type, Instant nowUtc) {
        TableSettings settings = properties.getTables().settingsOf(type);
        String parentTable = PostgresLogTableNames.tableName(type);
        if (settings.getKeepPartitions() == 0) {
            log.info("日志表 {} 保留分区数为 0，跳过删除", parentTable);
            return;
        }

        // 1. 计算最早需要保留的日期，数据库缺少某个周期不会使更早的数据被保留
        Instant retainFrom = LogPartitionPlanner.calculateRetentionStart(
            settings.getPartition(), settings.getKeepPartitions(), nowUtc);
        Set<String> existingPartitionNames = logPartitionManager.listPartitionNames(parentTable);

        // 2. 仅删除完整落在窗口之前的实际日期分区，DEFAULT 分区与未知命名不参与
        int dropped = existingPartitionNames.stream()
            .filter(name -> shouldDrop(parentTable, name, settings.getPartition(), retainFrom))
            .mapToInt(name -> {
                logPartitionManager.removePartition(parentTable, name);
                return 1;
            })
            .sum();

        log.info("日志表 {} 保留期清理完成，删除分区 {} 个", parentTable, dropped);
    }

    /**
     * 只有分区上界不晚于保留截止点时才允许删除，避免误删区间内仍需保留的日志
     *
     * @param parentTable   日志主表名
     * @param partitionName 日期分区名
     * @param granularity   分区粒度
     * @param retainFrom    最早保留周期起点
     * @return {@code true} 可以分离并删除该分区
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private boolean shouldDrop(String parentTable, String partitionName, PartitionGranularity granularity, Instant retainFrom) {
        // DEFAULT 和无法识别日期的分区不会得到起点，统一保留不删
        Optional<Instant> start = LogPartitionPlanner.parsePartitionStart(parentTable, partitionName, granularity);
        if (start.isEmpty()) {
            return false;
        }

        // 按整个分区的上界判断，不能因起点过期就删除仍覆盖保留窗口的分区
        Instant upper = partitionEndExclusive(start.get(), granularity);
        return !upper.isAfter(retainFrom);
    }

    /**
     * 分区上界是起点加一个月或一天
     *
     * @param start       区间起点
     * @param granularity 分区粒度
     * @return {@link Instant} 上界
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    private Instant partitionEndExclusive(Instant start, PartitionGranularity granularity) {
        // 月份长短不同，月分区按自然月推进；日分区按 UTC 的一天推进
        return switch (granularity) {
            case MONTH -> start.atOffset(ZoneOffset.UTC).plusMonths(1).toInstant();
            case DAY -> start.plus(1, ChronoUnit.DAYS);
        };
    }
}
