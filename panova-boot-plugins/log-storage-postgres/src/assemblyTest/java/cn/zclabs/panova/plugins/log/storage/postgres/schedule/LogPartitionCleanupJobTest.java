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

import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties.TableSettings;
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionManager;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Instant;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 按 keep-partitions 和 UTC 周期清理，覆盖 keep=0、边界和非法日名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
@ExtendWith(MockitoExtension.class)
class LogPartitionCleanupJobTest {

    @Mock
    private LogPartitionManager logPartitionManager;

    @Mock
    private PostgresLogStorageProperties.Tables tables;

    /**
     * 被测分区清理任务，验证保留策略执行
     */
    private LogPartitionCleanupJob logPartitionCleanupJob;

    /**
     * 默认日切 keep=10，月切用例单独覆盖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-17
     */
    @BeforeEach
    void setUp() {
        I18nTestSupport.initialize();
        when(tables.settingsOf(any(LogType.class)))
            .thenReturn(new TableSettings(PartitionGranularity.DAY, 10));
        when(logPartitionManager.listPartitionNames(anyString())).thenReturn(Set.of());
        PostgresLogStorageProperties properties = new PostgresLogStorageProperties();
        properties.setTables(tables);
        logPartitionCleanupJob = new LogPartitionCleanupJob(logPartitionManager, properties);
    }

    @Test
    void keepZeroSkipsDeleteAndDoesNotAffectOtherTables() {
        when(tables.settingsOf(LogType.OPERATION))
            .thenReturn(new TableSettings(PartitionGranularity.MONTH, 0));
        when(tables.settingsOf(LogType.API))
            .thenReturn(new TableSettings(PartitionGranularity.DAY, 10));
        when(logPartitionManager.listPartitionNames("log_api"))
            .thenReturn(Set.of("log_api_20260905"));

        logPartitionCleanupJob.removeExpiredPartitions(Instant.parse("2026-09-15T08:00:00Z"));

        verify(logPartitionManager, never()).listPartitionNames("log_operation");
        verify(logPartitionManager, never()).removePartition("log_operation", "log_operation_202511");
        verify(logPartitionManager).removePartition("log_api", "log_api_20260905");
    }

    @Test
    void monthlyKeepTenDropsNovember2025AndKeepsDecember() {
        when(tables.settingsOf(LogType.OPERATION))
            .thenReturn(new TableSettings(PartitionGranularity.MONTH, 10));
        when(logPartitionManager.listPartitionNames("log_operation"))
            .thenReturn(Set.of("log_operation_202511", "log_operation_202512", "log_operation_202609",
                "log_operation_202612", "log_operation_default"));

        logPartitionCleanupJob.removeExpiredPartitions(Instant.parse("2026-09-15T08:00:00Z"));

        verify(logPartitionManager).removePartition("log_operation", "log_operation_202511");
        verify(logPartitionManager, never()).removePartition("log_operation", "log_operation_202512");
        verify(logPartitionManager, never()).removePartition("log_operation", "log_operation_202609");
        verify(logPartitionManager, never()).removePartition("log_operation", "log_operation_202612");
        verify(logPartitionManager, never()).removePartition("log_operation", "log_operation_default");
    }

    @Test
    void dailyKeepTenDropsSeptemberFifthAndKeepsSixth() {
        when(logPartitionManager.listPartitionNames("log_api"))
            .thenReturn(Set.of("log_api_20260905", "log_api_20260906", "log_api_20260915",
                "log_api_20260922", "log_api_default", "log_api_20260230", "log_api_weird"));

        logPartitionCleanupJob.removeExpiredPartitions(Instant.parse("2026-09-15T08:00:00Z"));

        verify(logPartitionManager).removePartition("log_api", "log_api_20260905");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_20260906");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_20260915");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_20260922");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_default");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_20260230");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_weird");
    }

    @Test
    void keepOneDropsPreviousUtcPeriodOnly() {
        when(tables.settingsOf(LogType.API))
            .thenReturn(new TableSettings(PartitionGranularity.DAY, 1));
        when(logPartitionManager.listPartitionNames("log_api"))
            .thenReturn(Set.of("log_api_20260914", "log_api_20260915"));

        logPartitionCleanupJob.removeExpiredPartitions(Instant.parse("2026-09-15T00:00:00Z"));

        verify(logPartitionManager).removePartition("log_api", "log_api_20260914");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_20260915");
    }

    @Test
    void missingPeriodDoesNotExtendWindow() {
        when(logPartitionManager.listPartitionNames("log_api"))
            .thenReturn(Set.of("log_api_20260901", "log_api_20260915"));

        logPartitionCleanupJob.removeExpiredPartitions(Instant.parse("2026-09-15T08:00:00Z"));

        verify(logPartitionManager).removePartition("log_api", "log_api_20260901");
        verify(logPartitionManager, never()).removePartition("log_api", "log_api_20260915");
    }

    @Test
    void continuesOtherTablesWhenOneTableCleanupFails() {
        when(logPartitionManager.listPartitionNames("log_operation"))
            .thenReturn(Set.of("log_operation_20260701"));
        when(logPartitionManager.listPartitionNames("log_api"))
            .thenReturn(Set.of("log_api_20260905"));
        doThrow(new IllegalStateException("partition lock timeout"))
            .when(logPartitionManager).removePartition("log_operation", "log_operation_20260701");

        logPartitionCleanupJob.removeExpiredPartitions(Instant.parse("2026-09-15T08:00:00Z"));

        verify(logPartitionManager).removePartition("log_api", "log_api_20260905");
    }
}
