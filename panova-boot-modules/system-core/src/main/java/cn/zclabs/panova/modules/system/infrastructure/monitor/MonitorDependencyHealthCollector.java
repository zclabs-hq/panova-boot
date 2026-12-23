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

import cn.zclabs.panova.modules.system.api.enums.MonitorDependencyStatus;
import cn.zclabs.panova.modules.system.api.monitor.dto.MonitorDependencyHealthDTO;
import cn.zclabs.panova.modules.system.api.monitor.spi.MonitorDependencyHealthProvider;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorMessageQueueSummary;
import cn.zclabs.panova.modules.system.domain.model.MonitorTaskQueueSummary;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTaskRepository;
import cn.zclabs.panova.modules.system.infrastructure.template.GotenbergClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 聚合全系统依赖服务健康状态与队列积压情况，带短时本地缓存防止监控轮询高频探活阻塞
 * 可选插件（如 {@code job-bridge}）通过 {@link MonitorDependencyHealthProvider} 上报，未装配时显示为未启用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class MonitorDependencyHealthCollector {

    /**
     * 独立调度中心在 SPI 中的标准编码
     */
    private static final String JOB_SERVER_CODE = "job-server";

    /**
     * PostgreSQL 活跃连接、长事务（超 30 秒）与锁等待统计 SQL
     */
    private static final String PG_ACTIVITY_SQL = """
        SELECT
            count(*) FILTER (WHERE state = 'active') AS active_connections,
            count(*) FILTER (WHERE state = 'active' AND now() - query_start > interval '30 seconds') AS long_queries,
            count(*) FILTER (WHERE wait_event_type = 'Lock') AS blocked_locks
        FROM pg_stat_activity
        WHERE datname = current_database()
        """;

    /**
     * 近 24 小时统计窗口
     */
    private static final Duration LAST_24H = Duration.ofHours(24);

    /**
     * 默认缓存时长
     */
    private static final Duration DEFAULT_CACHE_TTL = Duration.ofSeconds(30);

    private final ObjectProvider<JdbcTemplate> jdbcTemplateProvider;

    private final SysTaskRepository sysTaskRepository;
    private final SysMessageDeliveryRepository sysMessageDeliveryRepository;

    private final List<MonitorDependencyHealthProvider> dependencyHealthProviders;

    private final MonitorProperties monitorProperties;

    /**
     * 缓存过期时，每个应用实例只允许一个线程重新检查依赖
     */
    private final Object refreshLock = new Object();

    /**
     * 暂存最近的检查结果，避免每次刷新概览都访问外部服务
     */
    private volatile CachedDependencies cached;

    /**
     * 采集或读取缓存的全系统依赖健康总览
     *
     * @return {@link SysMonitorVO.Dependencies} 全系统依赖健康总览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SysMonitorVO.Dependencies collect() {
        return collectAt(Instant.now());
    }

    /**
     * 按指定时刻采集或命中缓存，便于测试验证缓存生效与过期刷新
     *
     * @param now 当前时刻
     * @return {@link SysMonitorVO.Dependencies} 全系统依赖健康总览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SysMonitorVO.Dependencies collectAt(Instant now) {
        // 1. 命中未过期本地缓存时直接返回，避免并发检查外部依赖
        CachedDependencies snapshot = cached;
        if (snapshot != null && now.isBefore(snapshot.expiresAt())) {
            return snapshot.dependencies();
        }

        // 2. 加锁二次检查缓存后采集数据库、队列与各 SPI 依赖健康状态
        synchronized (refreshLock) {
            CachedDependencies lockedSnapshot = cached;
            if (lockedSnapshot != null && now.isBefore(lockedSnapshot.expiresAt())) {
                return lockedSnapshot.dependencies();
            }

            Instant failedSince = now.minus(LAST_24H);
            AtomicBoolean queryFailed = new AtomicBoolean(false);
            SysMonitorVO.Postgres postgres = probePostgres(queryFailed);
            SysMonitorVO.TaskQueue taskQueue = queryTaskQueue(failedSince, queryFailed);
            SysMonitorVO.MessageQueue messageQueue = queryMessageQueue(failedSince, queryFailed);

            SysMonitorVO.ExternalService jobServer = disabledService(JOB_SERVER_CODE);
            SysMonitorVO.ExternalService pdfConversion = disabledService(GotenbergClient.DEPENDENCY_CODE);
            List<SysMonitorVO.ExternalService> extraServices = new ArrayList<>();

            if (ObjectUtils.isNotEmpty(dependencyHealthProviders)) {
                for (MonitorDependencyHealthProvider provider : dependencyHealthProviders) {
                    SysMonitorVO.ExternalService service = invokeProviderSafely(provider);
                    if (service == null) {
                        continue;
                    }
                    if (JOB_SERVER_CODE.equals(service.code())) {
                        jobServer = service;
                    } else if (GotenbergClient.DEPENDENCY_CODE.equals(service.code())) {
                        pdfConversion = service;
                    } else {
                        extraServices.add(service);
                    }
                }
            }

            // 3. 汇总全部依赖状态，数据库和队列查询均成功时才写入本地缓存
            SysMonitorVO.Dependencies result = SysMonitorVO.Dependencies.builder()
                .postgres(postgres)
                .taskQueue(taskQueue)
                .messageQueue(messageQueue)
                .jobServer(jobServer)
                .pdfConversion(pdfConversion)
                .extraServices(List.copyOf(extraServices))
                .build();

            Duration ttl = Objects.requireNonNullElse(monitorProperties.getDependencyCacheTtl(), DEFAULT_CACHE_TTL);
            if (!queryFailed.get() && !ttl.isNegative() && !ttl.isZero()) {
                cached = new CachedDependencies(result, now.plus(ttl));
            }
            return result;
        }
    }

    /**
     * 查询 PostgreSQL 活跃连接、长事务与锁等待，非 PostgreSQL 或查询失败时返回 UNKNOWN
     *
     * @param queryFailed 查询异常标记，查询失败时置为 true 以跳过缓存
     * @return {@link SysMonitorVO.Postgres} PostgreSQL 运行状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysMonitorVO.Postgres probePostgres(AtomicBoolean queryFailed) {
        JdbcTemplate jdbcTemplate = jdbcTemplateProvider.getIfAvailable();
        if (jdbcTemplate == null) {
            return SysMonitorVO.Postgres.builder()
                .status(MonitorDependencyStatus.UNKNOWN)
                .build();
        }
        try {
            return jdbcTemplate.queryForObject(PG_ACTIVITY_SQL, (rs, _) -> SysMonitorVO.Postgres.builder()
                .status(MonitorDependencyStatus.UP)
                .activeConnections(rs.getLong("active_connections"))
                .longRunningQueries(rs.getLong("long_queries"))
                .blockedLocks(rs.getLong("blocked_locks"))
                .build());
        } catch (RuntimeException ex) {
            queryFailed.set(true);
            log.debug("查询 PostgreSQL 连接状态失败，返回 UNKNOWN", ex);
            return SysMonitorVO.Postgres.builder()
                .status(MonitorDependencyStatus.UNKNOWN)
                .build();
        }
    }

    /**
     * 查询后台任务队列汇总，查询失败时返回零值并标记跳过缓存
     *
     * @param failedSince 失败统计起始时刻
     * @param queryFailed 查询异常标记，查询失败时置为 true 以跳过缓存
     * @return {@link SysMonitorVO.TaskQueue} 任务队列汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysMonitorVO.TaskQueue queryTaskQueue(Instant failedSince, AtomicBoolean queryFailed) {
        try {
            MonitorTaskQueueSummary summary = Objects.requireNonNullElse(
                sysTaskRepository.countMonitorSummary(failedSince), MonitorTaskQueueSummary.EMPTY);
            return SysMonitorVO.TaskQueue.builder()
                .pendingCount(summary.pendingCount())
                .runningCount(summary.runningCount())
                .failedLast24h(summary.failedLast24h())
                .build();
        } catch (RuntimeException ex) {
            queryFailed.set(true);
            log.warn("统计后台任务队列积压失败", ex);
            return SysMonitorVO.TaskQueue.builder().build();
        }
    }

    /**
     * 查询消息投递积压汇总，查询失败时返回零值并标记跳过缓存
     *
     * @param failedSince 失败统计起始时刻
     * @param queryFailed 查询异常标记，查询失败时置为 true 以跳过缓存
     * @return {@link SysMonitorVO.MessageQueue} 消息队列积压汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysMonitorVO.MessageQueue queryMessageQueue(Instant failedSince, AtomicBoolean queryFailed) {
        try {
            MonitorMessageQueueSummary summary = Objects.requireNonNullElse(
                sysMessageDeliveryRepository.countMonitorBacklog(failedSince), MonitorMessageQueueSummary.EMPTY);
            return SysMonitorVO.MessageQueue.builder()
                .pendingCount(summary.pendingCount())
                .failedLast24h(summary.failedLast24h())
                .build();
        } catch (RuntimeException ex) {
            queryFailed.set(true);
            log.warn("统计消息投递队列积压失败", ex);
            return SysMonitorVO.MessageQueue.builder().build();
        }
    }

    /**
     * 构造默认未启用状态的外接依赖展示对象
     *
     * @param code 依赖服务编码
     * @return {@link SysMonitorVO.ExternalService} 状态为 DISABLED 的依赖展示对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static SysMonitorVO.ExternalService disabledService(String code) {
        return SysMonitorVO.ExternalService.builder()
            .code(code)
            .status(MonitorDependencyStatus.DISABLED)
            .build();
    }

    /**
     * 安全调用单个 SPI 提供方，防止某个可选插件异常影响整个监控概览
     *
     * @param provider 依赖健康提供方
     * @return {@link SysMonitorVO.ExternalService} 依赖状态，提供方返回空时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private SysMonitorVO.ExternalService invokeProviderSafely(MonitorDependencyHealthProvider provider) {
        try {
            MonitorDependencyHealthDTO dto = provider.checkHealth();
            if (dto == null) {
                return null;
            }
            return toExternalService(dto, dto.code());
        } catch (RuntimeException ex) {
            log.warn("调用可选依赖健康探针失败: provider={}", provider.getClass().getSimpleName(), ex);
            return null;
        }
    }

    /**
     * 将 SPI DTO 转为监控概览展示对象
     *
     * @param dto          健康检查结果 DTO
     * @param fallbackCode 缺省编码
     * @return {@link SysMonitorVO.ExternalService} 外部依赖展示对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static SysMonitorVO.ExternalService toExternalService(MonitorDependencyHealthDTO dto, String fallbackCode) {
        if (dto == null) {
            return SysMonitorVO.ExternalService.builder()
                .code(fallbackCode)
                .status(MonitorDependencyStatus.UNKNOWN)
                .build();
        }
        return SysMonitorVO.ExternalService.builder()
            .code(StringUtils.defaultIfBlank(dto.code(), fallbackCode))
            .status(Objects.requireNonNullElse(dto.status(), MonitorDependencyStatus.UNKNOWN))
            .failedCount24h(dto.failedCount24h())
            .detail(dto.detail())
            .build();
    }

    /**
     * 带过期时刻的依赖健康缓存项
     *
     * @param dependencies 依赖健康快照
     * @param expiresAt    缓存失效时刻
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private record CachedDependencies(SysMonitorVO.Dependencies dependencies, Instant expiresAt) {
    }
}
