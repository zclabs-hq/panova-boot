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

import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties.TableSettings;
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionManager;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner.PartitionDefinition;
import cn.zclabs.panova.plugins.log.storage.postgres.startup.LogPartitionInitializer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证启动与调度的默认分区补偿，以及单表失败后的继续处理和调度结果
 *
 * @since 1.0.0 - 2026-05-17
 */
class LogPartitionJobResultTest {

    /** 分区操作替身 */
    private final LogPartitionManager manager = mock(LogPartitionManager.class);
    /** 日志表配置替身 */
    private final PostgresLogStorageProperties.Tables tables = mock(PostgresLogStorageProperties.Tables.class);
    /** 插件配置，表配置换成替身，预建提前量用默认值 */
    private final PostgresLogStorageProperties properties = new PostgresLogStorageProperties();
    /** 当前测试对应的任务执行上下文 */
    private PanovaJobContext jobContext;

    @BeforeEach
    void setUp() {
        I18nTestSupport.initialize();
        jobContext = new PanovaJobContext(1L, null, 1L, 1L, null, 0, 1);
        PanovaJobContext.set(jobContext);
        when(tables.settingsOf(any(LogType.class)))
            .thenReturn(new TableSettings(PartitionGranularity.DAY, 10));
        properties.setTables(tables);
        when(manager.listPartitionNames(anyString())).thenReturn(Set.of());
        when(manager.listPartitionNamesByParents(anyCollection())).thenReturn(Map.of());
        when(manager.findNonEmptyDefaultTables(anyCollection())).thenReturn(Set.of());
    }

    @AfterEach
    void tearDown() {
        PanovaJobContext.clear();
    }

    @Test
    void creationReportsPartialFailureAndRestoresContext() {
        when(manager.listPartitionNamesByParents(anyCollection()))
            .thenThrow(new IllegalStateException("batch lookup failure"));
        when(manager.listPartitionNames("log_operation"))
            .thenThrow(new IllegalStateException("test failure"));

        LogPartitionCreationJob job = new LogPartitionCreationJob(properties, manager);
        assertThrows(IllegalStateException.class, job::runScheduledCreation);

        verify(manager).listPartitionNames("log_api");
        assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void startupAndScheduleCompensateOnlyPopulatedPeriodsRegardlessOfRetention(boolean scheduled) {
        when(manager.findNonEmptyDefaultTables(anyCollection())).thenReturn(Set.of("log_exception", "log_login"));
        when(manager.listDefaultPartitionStarts("log_exception", PartitionGranularity.DAY))
            .thenReturn(List.of(Instant.parse("2020-09-05T00:00:00Z"), Instant.parse("2020-09-09T00:00:00Z")));
        when(tables.settingsOf(LogType.LOGIN)).thenReturn(new TableSettings(PartitionGranularity.MONTH, 1));
        when(manager.listDefaultPartitionStarts("log_login", PartitionGranularity.MONTH))
            .thenReturn(List.of(Instant.parse("2019-12-01T00:00:00Z"), Instant.parse("2020-02-01T00:00:00Z")));

        LogPartitionCreationJob job = new LogPartitionCreationJob(properties, manager);
        if (scheduled) {
            job.runScheduledCreation();
        } else {
            new LogPartitionInitializer(job).afterPropertiesSet();
        }

        ArgumentCaptor<PartitionDefinition> definitions = ArgumentCaptor.forClass(PartitionDefinition.class);
        verify(manager, atLeastOnce()).createPartition(definitions.capture());
        assertEquals(List.of(
            new PartitionDefinition("log_exception", "log_exception_20200905",
                Instant.parse("2020-09-05T00:00:00Z"), Instant.parse("2020-09-06T00:00:00Z")),
            new PartitionDefinition("log_exception", "log_exception_20200909",
                Instant.parse("2020-09-09T00:00:00Z"), Instant.parse("2020-09-10T00:00:00Z"))),
            definitions.getAllValues().stream().filter(definition -> definition.parentTable().equals("log_exception")
                && definition.from().isBefore(Instant.parse("2021-01-01T00:00:00Z"))).toList());
        assertEquals(List.of(
            new PartitionDefinition("log_login", "log_login_201912",
                Instant.parse("2019-12-01T00:00:00Z"), Instant.parse("2020-01-01T00:00:00Z")),
            new PartitionDefinition("log_login", "log_login_202002",
                Instant.parse("2020-02-01T00:00:00Z"), Instant.parse("2020-03-01T00:00:00Z"))),
            definitions.getAllValues().stream().filter(definition -> definition.parentTable().equals("log_login")
                && definition.from().isBefore(Instant.parse("2021-01-01T00:00:00Z"))).toList());
        verify(manager, never()).listDefaultPartitionStarts(eq("log_operation"), any());
        verify(manager, never()).listDefaultPartitionStarts(eq("log_data_change"), any());
        verify(manager, never()).listDefaultPartitionStarts(eq("log_api"), any());
        verify(manager, never()).countDefaultRows("log_operation");
        verify(manager, never()).removePartition(anyString(), anyString());
        assertNull(OriginContextHolder.get());
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void defaultCompensationFailureContinuesOtherTablesAndOnlyFailsScheduledRun(boolean scheduled) {
        PartitionDefinition failed = new PartitionDefinition("log_operation", "log_operation_20200905",
            Instant.parse("2020-09-05T00:00:00Z"), Instant.parse("2020-09-06T00:00:00Z"));
        when(manager.findNonEmptyDefaultTables(anyCollection())).thenReturn(Set.of("log_operation", "log_exception"));
        when(manager.listDefaultPartitionStarts("log_operation", PartitionGranularity.DAY))
            .thenReturn(List.of(failed.from()));
        doThrow(new IllegalStateException("test compensation failure")).when(manager).createPartition(failed);

        LogPartitionCreationJob job = new LogPartitionCreationJob(properties, manager);
        if (scheduled) {
            assertThrows(IllegalStateException.class, job::runScheduledCreation);
            assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        } else {
            assertDoesNotThrow(() -> new LogPartitionInitializer(job).afterPropertiesSet());
        }

        verify(manager).listDefaultPartitionStarts("log_exception", PartitionGranularity.DAY);
        assertNull(OriginContextHolder.get());
    }

    @Test
    void emptyDefaultsOnlyPrecreateCurrentAndAheadPeriods() {
        new LogPartitionInitializer(new LogPartitionCreationJob(properties, manager)).afterPropertiesSet();

        verify(manager, times(1)).listPartitionNamesByParents(anyCollection());
        verify(manager, times(1)).findNonEmptyDefaultTables(anyCollection());
        verify(manager, times(LogType.values().length * (properties.getPartition().getCreateAheadDays() + 1)))
            .createPartition(any(PartitionDefinition.class));
        verify(manager, never()).listPartitionNames(anyString());
        verify(manager, never()).listDefaultPartitionStarts(anyString(), any());
        verify(manager, never()).countDefaultRows(anyString());
        verify(manager, never()).removePartition(anyString(), anyString());
    }

    @Test
    void cleanupReportsPartialFailureAndRestoresContext() {
        when(manager.listPartitionNames("log_operation"))
            .thenThrow(new IllegalStateException("test failure"));
        when(manager.listPartitionNames("log_api"))
            .thenReturn(Set.of("log_api_20200101"));

        LogPartitionCleanupJob job = new LogPartitionCleanupJob(manager, properties);
        assertThrows(IllegalStateException.class, job::runScheduledCleanup);

        verify(manager).removePartition("log_api", "log_api_20200101");
        assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }
}
