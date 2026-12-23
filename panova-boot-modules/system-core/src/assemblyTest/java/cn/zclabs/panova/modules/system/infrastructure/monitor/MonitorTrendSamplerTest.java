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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.time.Duration;
import java.time.Instant;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证监控定时采样器的增量请求差值计算与 24 小时 Redis ZSET 裁剪写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@ExtendWith(MockitoExtension.class)
class MonitorTrendSamplerTest {

    @Mock
    private MonitorSnapshotCapturer snapshotCapturer;
    @Mock
    private RedisClient redisClient;
    @Mock
    private ThreadPoolTaskScheduler taskScheduler;

    /**
     * 被测定时采样器
     */
    private MonitorTrendSampler sampler;

    @BeforeEach
    void setUp() {
        MonitorTrendStore store = new MonitorTrendStore(redisClient);
        sampler = new MonitorTrendSampler(snapshotCapturer, store, new MonitorProperties(), taskScheduler);
    }

    @Test
    void snapshotPercentagesKeepMissingValuesAndDoNotAddFieldsToJson() {
        SysMonitorInstanceVO snapshot = SysMonitorInstanceVO.builder()
            .cpu(SysMonitorInstanceVO.Cpu.builder().systemUsage(1.2).processUsage(-0.1).build())
            .memory(SysMonitorInstanceVO.Memory.builder().heapUsed(10.0).heapMax(0.0).build())
            .disk(new SysMonitorInstanceVO.Disk(100.0, 25.0))
            .build();

        assertThat(snapshot.systemCpuPercent()).isEqualTo(100.0);
        assertThat(snapshot.processCpuPercent()).isZero();
        assertThat(snapshot.heapUsagePercent()).isNull();
        assertThat(snapshot.dbPoolUsagePercent()).isNull();
        assertThat(snapshot.diskUsagePercent()).isEqualTo(75.0);
        assertThat(JsonUtils.requireObjectNode(snapshot).propertyNames()).doesNotContain(
            "systemCpuPercent", "processCpuPercent", "heapUsagePercent", "dbPoolUsagePercent", "diskUsagePercent");
    }

    @Test
    @DisplayName("首次采样不产出 HTTP 差值，二次采样准确计算增量请求、5xx 错误、QPS、平均耗时并裁剪 24 小时旧点")
    void sampleOnceShouldComputeHttpDeltaAndTrim24hHistory() {
        Instant t1 = Instant.parse("2026-12-06T08:00:00Z");
        Instant t2 = Instant.parse("2026-12-06T08:01:00Z");
        when(snapshotCapturer.capture())
            .thenReturn(snapshot("node-1:100", t1, 0.25, 0.10, 512.0, 1024.0, 3.0, 100.0, 2.0, 1000.0))
            .thenReturn(snapshot("node-1:100", t2, 0.40, 0.15, 768.0, 1024.0, 5.0, 220.0, 5.0, 3400.0));

        MonitorTrendPoint first = sampler.sampleOnce();
        assertThat(first.systemCpuPercent()).isCloseTo(25.0, within(0.01));
        assertThat(first.processCpuPercent()).isCloseTo(10.0, within(0.01));
        assertThat(first.heapUsagePercent()).isCloseTo(50.0, within(0.01));
        assertThat(first.dbActiveConnections()).isEqualTo(3.0);
        assertThat(first.requestDelta()).isNull();
        assertThat(first.errorDelta()).isNull();
        assertThat(first.requestRate()).isNull();
        assertThat(first.avgTimeMs()).isNull();

        MonitorTrendPoint second = sampler.sampleOnce();
        assertThat(second.systemCpuPercent()).isCloseTo(40.0, within(0.01));
        assertThat(second.heapUsagePercent()).isCloseTo(75.0, within(0.01));
        assertThat(second.requestDelta()).isCloseTo(120.0, within(0.01));
        assertThat(second.errorDelta()).isCloseTo(3.0, within(0.01));
        assertThat(second.requestRate()).isCloseTo(2.0, within(0.01));
        assertThat(second.avgTimeMs()).isCloseTo(20.0, within(0.01));

        long expectedCutoff = t2.toEpochMilli() - Duration.ofHours(24).toMillis();
        ArgumentCaptor<MonitorTrendPoint> pointCaptor = ArgumentCaptor.forClass(MonitorTrendPoint.class);
        verify(redisClient).zsetAddObjectAndTrim(
            eq(MonitorRedisKeys.historyKey("node-1:100")),
            pointCaptor.capture(),
            eq((double) t2.toEpochMilli()),
            eq((double) expectedCutoff),
            eq(Duration.ofHours(25)));
        assertThat(pointCaptor.getValue()).isEqualTo(second);

        verify(redisClient).hashPutAllAndExpire(
            eq(MonitorRedisKeys.KNOWN_INSTANCES_KEY),
            eq(Map.of("node-1:100", Long.toString(t2.toEpochMilli()))),
            eq(MonitorRedisKeys.KNOWN_INSTANCES_TTL));
    }

    @Test
    @DisplayName("累计请求计数回退时不输出负数差值")
    void sampleOnceShouldResetDeltaWhenCounterDrops() {
        Instant t1 = Instant.parse("2026-12-06T08:00:00Z");
        Instant t2 = Instant.parse("2026-12-06T08:01:00Z");
        when(snapshotCapturer.capture())
            .thenReturn(snapshot("node-1:100", t1, 0.2, 0.1, 100.0, 1000.0, 1.0, 500.0, 10.0, 5000.0))
            .thenReturn(snapshot("node-1:100", t2, 0.2, 0.1, 100.0, 1000.0, 1.0, 50.0, 1.0, 500.0));

        sampler.sampleOnce();
        MonitorTrendPoint afterReset = sampler.sampleOnce();

        assertThat(afterReset.requestDelta()).isNull();
        assertThat(afterReset.errorDelta()).isNull();
        assertThat(afterReset.requestRate()).isNull();
        assertThat(afterReset.avgTimeMs()).isNull();
    }

    @Test
    @DisplayName("配置开启采样时在启动后按固定频率向 Spring 调度器登记任务")
    void startSamplingShouldScheduleOnSpringTaskScheduler() {
        MonitorProperties properties = new MonitorProperties();
        properties.setSamplingEnabled(true);
        properties.setSamplingInterval(Duration.ofSeconds(60));
        MonitorTrendSampler enabledSampler = new MonitorTrendSampler(
            snapshotCapturer, new MonitorTrendStore(redisClient), properties, taskScheduler);

        enabledSampler.startSampling();

        verify(taskScheduler).scheduleAtFixedRate(any(Runnable.class), any(Instant.class), eq(Duration.ofSeconds(60)));
    }

    @Test
    @DisplayName("重复触发就绪事件只登记一次定时采样任务，且乱序旧样本不覆盖新计数基准")
    void startSamplingIsIdempotentAndHttpDeltaMaintainsMonotonicOrdering() {
        MonitorProperties properties = new MonitorProperties();
        properties.setSamplingEnabled(true);
        properties.setSamplingInterval(Duration.ofSeconds(60));
        MonitorTrendSampler enabledSampler = new MonitorTrendSampler(
            snapshotCapturer, new MonitorTrendStore(redisClient), properties, taskScheduler);

        enabledSampler.startSampling();
        enabledSampler.startSampling();
        verify(taskScheduler, times(1)).scheduleAtFixedRate(any(Runnable.class), any(Instant.class),
            eq(Duration.ofSeconds(60)));

        Instant t1 = Instant.parse("2026-12-06T08:00:00Z");
        Instant t2 = Instant.parse("2026-12-06T08:01:00Z");
        Instant stale = Instant.parse("2026-12-06T07:59:30Z");
        Instant t3 = Instant.parse("2026-12-06T08:02:00Z");
        when(snapshotCapturer.capture())
            .thenReturn(snapshot("node-1:100", t1, 0.2, 0.1, 100.0, 1000.0, 1.0, 100.0, 1.0, 1000.0))
            .thenReturn(snapshot("node-1:100", t2, 0.2, 0.1, 100.0, 1000.0, 1.0, 220.0, 3.0, 2200.0))
            .thenReturn(snapshot("node-1:100", stale, 0.2, 0.1, 100.0, 1000.0, 1.0, 50.0, 0.0, 500.0))
            .thenReturn(snapshot("node-1:100", t3, 0.2, 0.1, 100.0, 1000.0, 1.0, 280.0, 4.0, 2800.0));

        sampler.sampleOnce();
        sampler.sampleOnce();
        MonitorTrendPoint stalePoint = sampler.sampleOnce();
        assertThat(stalePoint.requestDelta()).isNull();

        // 若旧样本未覆盖 t2 基准，则 t3 相对 t2 增量为 60 而非 230
        MonitorTrendPoint nextPoint = sampler.sampleOnce();
        assertThat(nextPoint.requestDelta()).isCloseTo(60.0, within(0.01));
    }

    private static SysMonitorInstanceVO snapshot(String instanceId, Instant capturedAt, double sysCpu, double procCpu,
                                                 double heapUsed, double heapMax, double dbActive,
                                                 double requestCount, double errorCount, double totalTimeMs) {
        return SysMonitorInstanceVO.builder()
            .instanceId(instanceId)
            .capturedAt(capturedAt)
            .cpu(SysMonitorInstanceVO.Cpu.builder().systemUsage(sysCpu).processUsage(procCpu).build())
            .memory(SysMonitorInstanceVO.Memory.builder().heapUsed(heapUsed).heapMax(heapMax).build())
            .datasource(SysMonitorInstanceVO.Datasource.builder().active(dbActive).max(20.0).build())
            .http(SysMonitorInstanceVO.Http.builder()
                .requestCount(requestCount)
                .errorCount(errorCount)
                .totalTimeMs(totalTimeMs)
                .build())
            .build();
    }
}
