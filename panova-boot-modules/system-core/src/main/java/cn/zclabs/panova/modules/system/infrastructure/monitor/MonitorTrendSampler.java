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

import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.Objects;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 定时采集本实例快照并写入 Redis 24 小时历史趋势，同时在内存中计算单周期 HTTP 请求增量、错误增量与平均耗时
 * 使用 Spring 托管的 {@link ThreadPoolTaskScheduler} 执行，受 {@code panova.monitor.sampling-enabled} 开关控制
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Component
public class MonitorTrendSampler {

    /**
     * 允许配置的最小采样间隔，避免误配导致 Redis 写入过频
     */
    private static final Duration MIN_SAMPLING_INTERVAL = Duration.ofSeconds(10);

    /**
     * 采集本实例快照
     */
    private final MonitorSnapshotCapturer monitorSnapshotCapturer;

    /**
     * 写入快照、已知实例心跳和 24 小时趋势
     */
    private final MonitorTrendStore monitorTrendStore;

    /**
     * 采样开关与间隔配置
     */
    private final MonitorProperties monitorProperties;

    /**
     * Spring 托管的监控调度器
     */
    private final ThreadPoolTaskScheduler monitorTaskScheduler;

    /**
     * 上一轮采集时的 HTTP 累计计数，用于计算本周期请求差值与平均耗时
     */
    private final AtomicReference<HttpCounterSample> previousHttpSample = new AtomicReference<>();

    /**
     * 防止重复响应就绪事件启动多个采样调度任务的幂等标记
     */
    private final AtomicBoolean started = new AtomicBoolean(false);

    /**
     * 已启动的定时采样句柄，应用关闭时取消
     */
    private volatile ScheduledFuture<?> samplingTask;

    /**
     * 注入采集器、存储、配置与 Spring 托管调度器
     *
     * @param monitorSnapshotCapturer 本实例快照采集器
     * @param monitorTrendStore       监控快照与趋势存储
     * @param monitorProperties       监控采样配置
     * @param monitorTaskScheduler    监控调度器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MonitorTrendSampler(MonitorSnapshotCapturer monitorSnapshotCapturer,
                               MonitorTrendStore monitorTrendStore,
                               MonitorProperties monitorProperties,
                               @Qualifier("monitorTaskScheduler") ThreadPoolTaskScheduler monitorTaskScheduler) {
        this.monitorSnapshotCapturer = monitorSnapshotCapturer;
        this.monitorTrendStore = monitorTrendStore;
        this.monitorProperties = monitorProperties;
        this.monitorTaskScheduler = monitorTaskScheduler;
    }

    /**
     * 应用启动就绪后按配置启动定时采样
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @EventListener(ApplicationReadyEvent.class)
    public void startSampling() {
        if (!monitorProperties.isSamplingEnabled() || !started.compareAndSet(false, true)) {
            return;
        }
        Duration configured = Objects.requireNonNullElse(monitorProperties.getSamplingInterval(), Duration.ofSeconds(60));
        Duration interval = configured.compareTo(MIN_SAMPLING_INTERVAL) < 0 ? MIN_SAMPLING_INTERVAL : configured;
        samplingTask = monitorTaskScheduler.scheduleAtFixedRate(this::sampleSafely, Instant.now(), interval);
    }

    /**
     * 应用关闭时停止定时采样任务
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @PreDestroy
    public void stopSampling() {
        started.set(false);
        ScheduledFuture<?> current = samplingTask;
        if (current != null) {
            current.cancel(false);
        }
    }

    /**
     * 执行单次快照采集与趋势点写入，返回生成的趋势点
     *
     * @return {@link MonitorTrendPoint} 本次写入的趋势点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MonitorTrendPoint sampleOnce() {
        SysMonitorInstanceVO snapshot = monitorSnapshotCapturer.capture();
        monitorTrendStore.storeSnapshot(snapshot);

        MonitorTrendPoint point = buildTrendPoint(snapshot);
        monitorTrendStore.recordTrendPoint(snapshot.instanceId(), point);
        return point;
    }

    /**
     * 捕获单次采样异常，Redis 短暂抖动时不中断后续周期
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void sampleSafely() {
        try {
            sampleOnce();
        } catch (RuntimeException ex) {
            log.warn("监控后台定时采样失败: errorType={}", ex.getClass().getSimpleName(), ex);
        }
    }

    /**
     * 根据当前快照和上一轮 HTTP 累计值计算本周期趋势点
     *
     * @param snapshot 当前快照
     * @return {@link MonitorTrendPoint} 轻量趋势点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private MonitorTrendPoint buildTrendPoint(SysMonitorInstanceVO snapshot) {
        Instant capturedAt = Objects.requireNonNullElseGet(snapshot.capturedAt(), Instant::now);
        long capturedAtMillis = capturedAt.toEpochMilli();

        SysMonitorInstanceVO.Datasource datasource = snapshot.datasource();
        SysMonitorInstanceVO.Http http = snapshot.http();

        HttpDelta delta = computeHttpDelta(capturedAtMillis, http);
        return MonitorTrendPoint.builder()
            .capturedAt(capturedAtMillis)
            .systemCpuPercent(snapshot.systemCpuPercent())
            .processCpuPercent(snapshot.processCpuPercent())
            .heapUsagePercent(snapshot.heapUsagePercent())
            .dbActiveConnections(datasource == null ? null : datasource.active())
            .requestDelta(delta.requestDelta())
            .errorDelta(delta.errorDelta())
            .requestRate(delta.requestRate())
            .avgTimeMs(delta.avgTimeMs())
            .build();
    }

    /**
     * 用相邻两次采集的 HTTP 累计值计算增量请求数、增量 5xx 错误数、QPS 与平均耗时
     * 首次采样或累计值回退（如指标重置）时不输出差值，避免出现负数
     *
     * @param capturedAtMillis 本次采集毫秒时间戳
     * @param http             当前 HTTP 累计统计
     * @return {@link HttpDelta} 本周期差值结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private HttpDelta computeHttpDelta(long capturedAtMillis, SysMonitorInstanceVO.Http http) {
        // 1. 只有拿到累计请求数时才建立采样基准
        if (http == null || http.requestCount() == null) {
            return HttpDelta.EMPTY;
        }
        HttpCounterSample current = new HttpCounterSample(
            capturedAtMillis, http.requestCount(), http.errorCount(), http.totalTimeMs());

        // 2. 只接受比当前基准更新的采样，并发更新时重新比较时间
        HttpCounterSample previous;
        while (true) {
            previous = previousHttpSample.get();
            if (previous != null && capturedAtMillis <= previous.capturedAtMillis()) {
                return HttpDelta.EMPTY;
            }
            if (previousHttpSample.compareAndSet(previous, current)) {
                break;
            }
        }

        // 3. 首次采样或计数器重置时只更新基准，下次再计算速率
        if (previous == null || current.requestCount() < previous.requestCount()) {
            return HttpDelta.EMPTY;
        }

        double requestDelta = current.requestCount() - previous.requestCount();
        double elapsedSeconds = (capturedAtMillis - previous.capturedAtMillis()) / 1000.0;
        Double errorDelta = null;
        if (current.errorCount() != null && previous.errorCount() != null
            && current.errorCount() >= previous.errorCount()) {
            errorDelta = current.errorCount() - previous.errorCount();
        }
        Double requestRate = elapsedSeconds > 0 ? requestDelta / elapsedSeconds : null;
        Double avgTimeMs = null;
        if (requestDelta > 0 && current.totalTimeMs() != null && previous.totalTimeMs() != null
            && current.totalTimeMs() >= previous.totalTimeMs()) {
            avgTimeMs = (current.totalTimeMs() - previous.totalTimeMs()) / requestDelta;
        }
        return new HttpDelta(requestDelta, errorDelta, requestRate, avgTimeMs);
    }

    /**
     * 单次采集时记录的 HTTP 累计计数基准
     *
     * @param capturedAtMillis 采集毫秒时间戳
     * @param requestCount     累计请求数
     * @param errorCount       累计 5xx 错误数
     * @param totalTimeMs      累计耗时毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private record HttpCounterSample(long capturedAtMillis, double requestCount, Double errorCount,
                                     Double totalTimeMs) {
    }

    /**
     * 单周期 HTTP 差值指标
     *
     * @param requestDelta 增量请求数
     * @param errorDelta   增量 5xx 错误数
     * @param requestRate  每秒请求数
     * @param avgTimeMs    平均耗时毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private record HttpDelta(Double requestDelta, Double errorDelta, Double requestRate, Double avgTimeMs) {

        /**
         * 无法计算差值时的空结果
         */
        private static final HttpDelta EMPTY = new HttpDelta(null, null, null, null);
    }
}
