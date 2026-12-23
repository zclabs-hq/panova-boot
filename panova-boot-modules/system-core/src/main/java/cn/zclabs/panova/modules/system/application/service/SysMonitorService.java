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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.RedisTopicManager;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.security.WorkspaceContextGuard;
import cn.zclabs.panova.modules.system.application.assembler.SysMonitorAssembler;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorTrendVO;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorDependencyHealthCollector;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorRedisKeys;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorSnapshotCapturer;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorTrendStore;
import com.google.common.primitives.Doubles;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.StringUtils;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;

/**
 * 汇总 Redis 中各实例的监控快照与 24 小时历史趋势，收到概览请求时通知各实例刷新快照
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-24
 */
@Service
@RequiredArgsConstructor
public class SysMonitorService {

    /**
     * 趋势查询支持的时间窗口
     */
    private static final Map<String, Duration> TREND_RANGES = Map.of(
        "1h", Duration.ofHours(1),
        "6h", Duration.ofHours(6),
        "24h", Duration.ofHours(24));

    private final RedisClient redisClient;
    private final RedisTopicManager redisTopicManager;
    private final MonitorSnapshotCapturer monitorSnapshotCapturer;
    private final MonitorTrendStore monitorTrendStore;

    private final SysMonitorAssembler sysMonitorAssembler;

    private final MonitorDependencyHealthCollector monitorDependencyHealthCollector;

    /**
     * 应用就绪后订阅采集通知，任何实例都可能被要求上报，不能等到本实例收到监控请求才订阅
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    @EventListener(ApplicationReadyEvent.class)
    public void subscribeCaptureTopic() {
        redisTopicManager.subscribe(MonitorRedisKeys.CAPTURE_TOPIC, this::onCaptureRequested);
    }

    /**
     * 汇总全部在线实例的监控快照
     * 其他实例收到通知后异步上报，本次读取最近已上报的快照，可能尚未包含本轮采集结果
     *
     * @return {@link SysMonitorVO} 监控概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    public SysMonitorVO getOverview() {
        WorkspaceContextGuard.assertPlatform();

        // 1. 本实例同步写入，保证响应里一定有处理这次请求的实例
        monitorTrendStore.storeSnapshot(monitorSnapshotCapturer.capture());

        // 2. 通知其他实例刷新，供下一轮读取
        redisTopicManager.publish(MonitorRedisKeys.CAPTURE_TOPIC, LogInstance.ID);

        // 3. 读取全部在线快照、清理已离线实例并汇总全系统依赖健康
        return SysMonitorVO.builder()
            .currentInstanceId(LogInstance.ID)
            .redis(buildRedisStatus())
            .instances(monitorTrendStore.findOnlineSnapshots())
            .dependencies(monitorDependencyHealthCollector.collect())
            .build();
    }

    /**
     * 查询指定实例在近 1 小时、6 小时或 24 小时的 Redis 历史趋势
     *
     * @param instanceId 实例标识，为空时默认查询当前处理请求的实例
     * @param range      时间窗口，支持 {@code 1h}、{@code 6h}、{@code 24h}
     * @return {@link SysMonitorTrendVO} 历史趋势结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public SysMonitorTrendVO getTrends(String instanceId, String range) {
        WorkspaceContextGuard.assertPlatform();

        String normalizedRange = StringUtils.defaultIfBlank(range, "1h").strip();
        Duration window = TREND_RANGES.get(normalizedRange);
        if (window == null) {
            throw BizException.i18n(ResultCode.PARAM_INVALID, "system.monitor.trend.range-invalid");
        }

        String targetInstanceId = StringUtils.defaultIfBlank(instanceId, LogInstance.ID).strip();
        Instant now = Instant.now();
        List<MonitorTrendPoint> points = monitorTrendStore.findTrendPoints(targetInstanceId, now.minus(window), now);
        return SysMonitorTrendVO.builder()
            .instanceId(targetInstanceId)
            .range(normalizedRange)
            .points(sysMonitorAssembler.toTrendPointVOList(points))
            .build();
    }

    /**
     * 收到其他实例的采集通知时写入本实例快照，本实例发出的通知已在请求内处理
     *
     * @param originInstanceId 发起通知的实例标识
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    private void onCaptureRequested(String originInstanceId) {
        if (LogInstance.ID.equals(originInstanceId)) {
            return;
        }

        monitorTrendStore.storeSnapshot(monitorSnapshotCapturer.capture());
    }

    /**
     * 读取 Redis 服务状态；Redis 由各实例共用，随概览返回一份，不进入实例快照
     *
     * @return {@link SysMonitorVO.Redis} Redis 服务状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    private SysMonitorVO.Redis buildRedisStatus() {
        Properties info = redisClient.serverInfo();
        return SysMonitorVO.Redis.builder()
            .version(info.getProperty("redis_version"))
            .usedMemoryBytes(parseMetric(info, "used_memory"))
            .connectedClients(parseMetric(info, "connected_clients"))
            .keyCount((double) redisClient.databaseSize())
            .hitRate(calculateHitRate(parseMetric(info, "keyspace_hits"), parseMetric(info, "keyspace_misses")))
            .build();
    }

    /**
     * 计算键命中率
     *
     * @param hits   命中次数
     * @param misses 未命中次数
     * @return {@link Double} 命中率，尚无读取或数据缺失时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    private static Double calculateHitRate(Double hits, Double misses) {
        if (hits == null || misses == null || hits + misses == 0) {
            return null;
        }

        return hits / (hits + misses);
    }

    /**
     * 解析 INFO 中的数值项
     *
     * @param info INFO 命令结果
     * @param name 项目名
     * @return {@link Double} 数值，缺失或无法解析时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    private static Double parseMetric(Properties info, String name) {
        return Doubles.tryParse(info.getProperty(name, Chars.EMPTY));
    }
}
