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

package cn.zclabs.panova.modules.system.infrastructure.monitor;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.job.PanovaJobExecutorEngine;
import cn.zclabs.panova.infrastructure.lock.DistributedLock;
import cn.zclabs.panova.modules.system.application.service.SysMonitorAlertService;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import cn.zclabs.panova.modules.system.infrastructure.schedule.MonitorAlertCheckJob;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 监控趋势存储清理、调度器池大小与告警巡检任务幂等启停测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
class MonitorAlertAndStoreTest {

    @Test
    void trendStorePrunesStaleKnownInstancesAndFindsMaxTimestampPoint() {
        RedisClient redisClient = mock(RedisClient.class);
        MonitorTrendStore store = new MonitorTrendStore(redisClient);
        Instant now = Instant.parse("2026-12-07T12:00:00Z");

        Map<Object, Object> entries = new LinkedHashMap<>();
        entries.put("fresh-node", String.valueOf(now.minus(Duration.ofHours(1)).toEpochMilli()));
        entries.put("expired-node", String.valueOf(now.minus(Duration.ofHours(25)).toEpochMilli()));
        entries.put("bad-node", "not-a-number");
        when(redisClient.hashGetAll(MonitorRedisKeys.KNOWN_INSTANCES_KEY)).thenReturn(entries);

        Map<String, Instant> known = store.findKnownInstances(now);
        assertThat(known).containsOnlyKeys("fresh-node");
        verify(redisClient).hashDelete(MonitorRedisKeys.KNOWN_INSTANCES_KEY, "expired-node", "bad-node");

        MonitorTrendPoint newer = MonitorTrendPoint.builder().capturedAt(2000L).build();
        when(redisClient.zsetLatestObjectByScore(eq(MonitorRedisKeys.historyKey("node-1")),
            eq(500D), eq(3000D), eq(MonitorTrendPoint.class)))
            .thenReturn(Optional.of(newer));

        assertThat(store.findLatestTrendPoint("node-1", Instant.ofEpochMilli(500L), Instant.ofEpochMilli(3000L)))
            .contains(newer);
    }

    @Test
    void monitorConfigurationUsesPoolSizeTwo() {
        ThreadPoolTaskScheduler scheduler = new MonitorConfiguration().monitorTaskScheduler();
        scheduler.initialize();
        try {
            assertThat(scheduler.getScheduledThreadPoolExecutor().getCorePoolSize()).isEqualTo(2);
        } finally {
            scheduler.shutdown();
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void monitorAlertCheckJobGuardsReadyEventOnceAndSkipsLockBusyOnSchedule() {
        SysMonitorAlertService alertService = mock(SysMonitorAlertService.class);
        MonitorProperties properties = new MonitorProperties();
        properties.setLocalAlertCheckEnabled(true);
        ThreadPoolTaskScheduler scheduler = mock(ThreadPoolTaskScheduler.class);
        ObjectProvider<PanovaJobExecutorEngine> engineProvider = mock(ObjectProvider.class);

        MonitorAlertCheckJob job = new MonitorAlertCheckJob(alertService, properties, scheduler, engineProvider);
        job.startLocalFallback();
        job.startLocalFallback();

        verify(scheduler, times(1)).scheduleAtFixedRate(any(Runnable.class), any(Instant.class),
            eq(Duration.ofSeconds(60)));

        when(alertService.checkAlerts()).thenThrow(BizException.i18n(DistributedLock.DEFAULT_MESSAGE));
        assertThatCode(job::checkOnSchedule).doesNotThrowAnyException();
    }
}
