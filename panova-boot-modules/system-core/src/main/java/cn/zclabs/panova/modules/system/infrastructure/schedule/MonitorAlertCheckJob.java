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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.context.BackgroundIdentity;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.job.PanovaJob;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.infrastructure.job.PanovaJobExecutorEngine;
import cn.zclabs.panova.infrastructure.lock.DistributedLock;
import cn.zclabs.panova.modules.system.application.service.SysMonitorAlertService;
import cn.zclabs.panova.modules.system.domain.model.MonitorAlertCheckSummary;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorProperties;
import jakarta.annotation.PreDestroy;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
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

/**
 * 系统监控阈值与实例失联告警巡检任务，建议在调度中心按每分钟调度一次
 * 本实例未启用任务执行器时，改由 Spring 托管调度器在进程内按周期触发，服务层分布式锁保证全集群每轮只执行一次
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Component
public class MonitorAlertCheckJob {

    /**
     * 任务名称，写入后台执行上下文
     */
    private static final String JOB_NAME = "monitor-alert-check";

    /**
     * 进程内巡检允许配置的最小周期
     */
    private static final Duration MIN_LOCAL_CHECK_INTERVAL = Duration.ofSeconds(15);

    /**
     * 告警巡检应用服务
     */
    private final SysMonitorAlertService sysMonitorAlertService;

    /**
     * 监控配置属性
     */
    private final MonitorProperties monitorProperties;

    /**
     * Spring 托管的监控调度器
     */
    private final ThreadPoolTaskScheduler monitorTaskScheduler;

    /**
     * 任务执行器引擎，存在时说明巡检由调度中心驱动，不再启动进程内巡检
     */
    private final ObjectProvider<PanovaJobExecutorEngine> jobExecutorEngineProvider;

    /**
     * 防止重复响应就绪事件启动多个进程内巡检任务的幂等标记
     */
    private final AtomicBoolean localFallbackStarted = new AtomicBoolean(false);

    /**
     * 进程内巡检句柄
     */
    private volatile ScheduledFuture<?> localCheckTask;

    /**
     * 注入告警服务、监控配置、Spring 托管调度器与可选的任务执行器
     *
     * @param sysMonitorAlertService    告警巡检服务
     * @param monitorProperties         监控配置
     * @param monitorTaskScheduler      监控调度器
     * @param jobExecutorEngineProvider 任务执行器引擎，未启用执行器时不存在
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public MonitorAlertCheckJob(SysMonitorAlertService sysMonitorAlertService,
                                MonitorProperties monitorProperties,
                                @Qualifier("monitorTaskScheduler") ThreadPoolTaskScheduler monitorTaskScheduler,
                                ObjectProvider<PanovaJobExecutorEngine> jobExecutorEngineProvider) {
        this.sysMonitorAlertService = sysMonitorAlertService;
        this.monitorProperties = monitorProperties;
        this.monitorTaskScheduler = monitorTaskScheduler;
        this.jobExecutorEngineProvider = jobExecutorEngineProvider;
    }

    /**
     * 调度中心触发的监控告警巡检入口
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @PanovaJob("panovaMonitorAlertCheck")
    public void checkOnSchedule() {
        BackgroundIdentity.runAsPlatform(JOB_NAME, () -> {
            try {
                MonitorAlertCheckSummary summary = sysMonitorAlertService.checkAlerts();
                PanovaJobContext.log("监控告警巡检完成: 在线实例 {}, 阈值告警 {}, 失联/异常告警 {}, 恢复通知 {}",
                    summary.checkedInstances(), summary.thresholdAlarms(),
                    summary.instanceDownAlarms(), summary.recoveryNotices());
            } catch (BizException ex) {
                if (DistributedLock.DEFAULT_MESSAGE.equals(ex.getMessageKey())) {
                    PanovaJobContext.log("监控告警巡检分布式锁已被其他实例持有，本轮跳过");
                    return;
                }
                throw ex;
            }
        });
    }

    /**
     * 应用就绪后，本实例未启用任务执行器且配置允许时启动进程内巡检，适用于未部署调度中心的部署形态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @EventListener(ApplicationReadyEvent.class)
    public void startLocalFallback() {
        if (!monitorProperties.isLocalAlertCheckEnabled()
            || jobExecutorEngineProvider.getIfAvailable() != null
            || !localFallbackStarted.compareAndSet(false, true)) {
            return;
        }
        Duration configured = Objects.requireNonNullElse(monitorProperties.getLocalAlertCheckInterval(),
            MIN_LOCAL_CHECK_INTERVAL);
        Duration interval = configured.compareTo(MIN_LOCAL_CHECK_INTERVAL) < 0 ? MIN_LOCAL_CHECK_INTERVAL : configured;
        localCheckTask = monitorTaskScheduler.scheduleAtFixedRate(this::runLocalFallbackSafely,
            Instant.now().plus(interval), interval);
    }

    /**
     * 应用关闭时取消进程内巡检
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @PreDestroy
    public void stopLocalFallback() {
        localFallbackStarted.set(false);
        ScheduledFuture<?> current = localCheckTask;
        if (current != null) {
            current.cancel(false);
        }
    }

    /**
     * 执行单轮进程内巡检；其他实例已持有分布式锁时静默跳过
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void runLocalFallbackSafely() {
        try {
            BackgroundIdentity.runAsPlatform(JOB_NAME, sysMonitorAlertService::checkAlerts);
        } catch (BizException ex) {
            if (DistributedLock.DEFAULT_MESSAGE.equals(ex.getMessageKey())) {
                log.debug("监控告警巡检分布式锁已被其他实例持有，本轮跳过");
                return;
            }
            log.warn("监控告警本地巡检失败: code={}, key={}", ex.getCode(), ex.getMessageKey(), ex);
        } catch (RuntimeException ex) {
            log.warn("监控告警本地巡检异常: errorType={}", ex.getClass().getSimpleName(), ex);
        }
    }
}
