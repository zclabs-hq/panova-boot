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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.cache.RedisTopicManager;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.modules.system.application.assembler.SysMonitorAssemblerImpl;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorTrendVO;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorVO;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorDependencyHealthCollector;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorRedisKeys;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorSnapshotCapturer;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorTrendStore;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SysMonitorServiceTest {

    @Mock
    private RedisClient redisClient;
    @Mock
    private RedisTopicManager redisTopicManager;
    @Mock
    private MonitorSnapshotCapturer monitorSnapshotCapturer;
    @Mock
    private MonitorDependencyHealthCollector dependencyHealthCollector;

    /**
     * 被测系统监控服务
     */
    private SysMonitorService sysMonitorService;

    /**
     * 本实例的快照
     */
    private final SysMonitorInstanceVO local = SysMonitorInstanceVO.builder()
        .instanceId(LogInstance.ID)
        .capturedAt(Instant.parse("2026-12-06T08:00:00Z"))
        .build();

    @BeforeEach
    void setUp() {
        MonitorTrendStore trendStore = new MonitorTrendStore(redisClient);
        sysMonitorService = new SysMonitorService(redisClient, redisTopicManager, monitorSnapshotCapturer,
            trendStore, new SysMonitorAssemblerImpl(), dependencyHealthCollector);
        when(monitorSnapshotCapturer.capture()).thenReturn(local);
        when(redisClient.serverInfo()).thenReturn(new Properties());
        when(dependencyHealthCollector.collect()).thenReturn(SysMonitorVO.Dependencies.builder().build());
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    @DisplayName("请求时写入本实例快照，通知其他实例，并按实例标识排序返回全部在线实例")
    void getOverviewShouldReturnAllOnlineInstances() {
        SysMonitorInstanceVO other = SysMonitorInstanceVO.builder().instanceId("a-host:1").build();
        when(redisClient.setMembers(MonitorRedisKeys.INSTANCES_KEY)).thenReturn(Set.of(LogInstance.ID, "a-host:1"));
        when(redisClient.getObjects(anyCollection(), eq(SysMonitorInstanceVO.class)))
            .thenReturn(Map.of(MonitorRedisKeys.snapshotKey(LogInstance.ID), local,
                MonitorRedisKeys.snapshotKey("a-host:1"), other));

        SysMonitorVO overview = sysMonitorService.getOverview();

        verify(redisClient).setObject(MonitorRedisKeys.snapshotKey(LogInstance.ID), local, Duration.ofSeconds(90));
        verify(redisClient).setAdd(MonitorRedisKeys.INSTANCES_KEY, LogInstance.ID);
        verify(redisTopicManager).publish(MonitorRedisKeys.CAPTURE_TOPIC, LogInstance.ID);
        assertThat(overview.currentInstanceId()).isEqualTo(LogInstance.ID);
        assertThat(overview.instances()).extracting(SysMonitorInstanceVO::instanceId)
            .isEqualTo(List.of(LogInstance.ID, "a-host:1").stream().sorted().toList());
        verify(redisClient, never()).setRemove(any(), any());
    }

    @Test
    @DisplayName("快照已过期的实例不返回，并从在线集合移除")
    void getOverviewShouldDropExpiredInstance() {
        when(redisClient.setMembers(MonitorRedisKeys.INSTANCES_KEY)).thenReturn(Set.of(LogInstance.ID, "gone:1"));
        when(redisClient.getObjects(anyCollection(), eq(SysMonitorInstanceVO.class)))
            .thenReturn(Map.of(MonitorRedisKeys.snapshotKey(LogInstance.ID), local));

        SysMonitorVO overview = sysMonitorService.getOverview();

        assertThat(overview.instances()).containsExactly(local);
        verify(redisClient).setRemove(MonitorRedisKeys.INSTANCES_KEY, "gone:1");
    }

    @Test
    @DisplayName("收到其他实例的通知时上报快照，收到自己发出的通知时跳过")
    void captureTopicShouldIgnoreOwnNotification() {
        sysMonitorService.subscribeCaptureTopic();
        @SuppressWarnings("unchecked")
        ArgumentCaptor<Consumer<String>> handler = ArgumentCaptor.forClass(Consumer.class);
        verify(redisTopicManager).subscribe(eq(MonitorRedisKeys.CAPTURE_TOPIC), handler.capture());

        handler.getValue().accept(LogInstance.ID);
        verify(monitorSnapshotCapturer, never()).capture();

        handler.getValue().accept("other:1");
        verify(monitorSnapshotCapturer, times(1)).capture();
        verify(redisClient).setObject(MonitorRedisKeys.snapshotKey(LogInstance.ID), local, Duration.ofSeconds(90));
    }

    @Test
    @DisplayName("Redis 状态由 INFO 解析，没有读取记录时命中率为空")
    void getOverviewShouldParseRedisInfo() {
        Properties info = new Properties();
        info.setProperty("redis_version", "8.0.0");
        info.setProperty("used_memory", "2048");
        info.setProperty("connected_clients", "3");
        info.setProperty("keyspace_hits", "0");
        info.setProperty("keyspace_misses", "0");
        when(redisClient.serverInfo()).thenReturn(info);
        when(redisClient.databaseSize()).thenReturn(7L);
        when(redisClient.setMembers(MonitorRedisKeys.INSTANCES_KEY)).thenReturn(Set.of());
        when(redisClient.getObjects(anyCollection(), eq(SysMonitorInstanceVO.class))).thenReturn(Map.of());

        SysMonitorVO.Redis redis = sysMonitorService.getOverview().redis();

        assertThat(redis.version()).isEqualTo("8.0.0");
        assertThat(redis.usedMemoryBytes()).isEqualTo(2048D);
        assertThat(redis.connectedClients()).isEqualTo(3D);
        assertThat(redis.keyCount()).isEqualTo(7D);
        assertThat(redis.hitRate()).isNull();
    }

    @Test
    @DisplayName("查询 6h 历史趋势时按指定实例从 Redis ZSET 读取并返回视图点")
    void getTrendsShouldReadRedisHistory() {
        MonitorTrendPoint point = MonitorTrendPoint.builder()
            .capturedAt(1_765_000_000_000L)
            .systemCpuPercent(32.5)
            .processCpuPercent(11.0)
            .heapUsagePercent(48.2)
            .dbActiveConnections(4.0)
            .requestDelta(120.0)
            .errorDelta(1.0)
            .requestRate(2.0)
            .avgTimeMs(18.5)
            .build();
        when(redisClient.zsetRangeObjectsByScore(eq(MonitorRedisKeys.historyKey("node-1:8080")),
            anyDouble(), anyDouble(), eq(MonitorTrendPoint.class)))
            .thenReturn(List.of(point));

        SysMonitorTrendVO result = sysMonitorService.getTrends("node-1:8080", "6h");

        assertThat(result.instanceId()).isEqualTo("node-1:8080");
        assertThat(result.range()).isEqualTo("6h");
        assertThat(result.points()).hasSize(1);
        assertThat(result.points().getFirst().systemCpuPercent()).isEqualTo(32.5);
        assertThat(result.points().getFirst().requestRate()).isEqualTo(2.0);
    }

    @Test
    @DisplayName("非法的趋势时间窗口与租户工作区越权访问会被拒绝")
    void getTrendsShouldRejectInvalidRangeAndTenantWorkspace() {
        assertThatThrownBy(() -> sysMonitorService.getTrends(LogInstance.ID, "7d"))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getCode())
            .isEqualTo(ResultCode.PARAM_INVALID.getCode());

        UserContextHolder.set(UserContext.ofSystem().withSession(
            UserContext.Session.builder().contextType(WorkspaceType.TENANT).tenantId(100L).build()));
        assertThatThrownBy(() -> sysMonitorService.getTrends(LogInstance.ID, "1h"))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getCode())
            .isEqualTo(ResultCode.API_PERMISSION_DENIED.getCode());
    }
}
