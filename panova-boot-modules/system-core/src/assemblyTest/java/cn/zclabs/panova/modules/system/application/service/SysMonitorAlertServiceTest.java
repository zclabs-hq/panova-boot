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

import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import cn.zclabs.panova.modules.system.domain.enums.MonitorAlertTarget;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import cn.zclabs.panova.modules.system.domain.model.MonitorAlertCheckSummary;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import cn.zclabs.panova.modules.system.domain.setting.MonitorAlertSetting;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAlarmMessageSceneProvider;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorRedisKeys;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorTrendStore;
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
import java.util.*;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证连续超标告警、冷却期内暂停重复通知、指标恢复和实例失联通知
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class SysMonitorAlertServiceTest {

    /**
     * 测试基准时间
     */
    private static final Instant T0 = Instant.parse("2026-12-06T08:00:00Z");

    /**
     * 模拟 Redis Hash 告警状态存储
     */
    private final Map<String, Map<Object, Object>> redisHashes = new HashMap<>();

    @Mock
    private SysSettingValueService settingValueService;
    @Mock
    private SysMessageSceneService messageSceneService;
    @Mock
    private SysMessageApi messageApi;
    @Mock
    private MonitorTrendStore trendStore;
    @Mock
    private RedisClient redisClient;

    /**
     * 被测告警巡检服务
     */
    private SysMonitorAlertService alertService;

    @BeforeEach
    void setUp() {
        redisHashes.clear();
        alertService = new SysMonitorAlertService(
            settingValueService, messageSceneService, messageApi, trendStore, redisClient);

        MonitorAlertSetting enabledPolicy = new MonitorAlertSetting(true, 85, 85, 80, 90, 5, 20, 3, 30, 180, true);
        when(settingValueService.getPlatformMonitorAlertSetting()).thenReturn(enabledPolicy);
        when(messageSceneService.getRuntimeScene(anyString())).thenReturn(new MessageSceneRuntime(true, List.of()));
        when(trendStore.findKnownInstances()).thenReturn(Map.of());
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.empty());

        when(redisClient.hashGetAll(anyString())).thenAnswer(invocation -> {
            Map<Object, Object> stored = redisHashes.get(invocation.<String>getArgument(0));
            return stored == null ? Map.of() : new HashMap<>(stored);
        });
        doAnswer(invocation -> {
            String key = invocation.getArgument(0);
            Map<String, String> fields = invocation.getArgument(1);
            redisHashes.computeIfAbsent(key, _ -> new HashMap<>()).putAll(fields);
            return null;
        }).when(redisClient).hashPutAllAndExpire(anyString(), anyMap(), any(Duration.class));
    }

    @Test
    @DisplayName("告警策略关闭时跳过全部检查，不发送任何通知")
    void disabledPolicySkipsAllChecks() {
        when(settingValueService.getPlatformMonitorAlertSetting()).thenReturn(MonitorAlertSetting.defaultSetting());

        MonitorAlertCheckSummary summary = alertService.checkAlertsAt(T0);

        assertThat(summary).isEqualTo(MonitorAlertCheckSummary.EMPTY);
        verify(messageApi, never()).send(any());
    }

    @Test
    @DisplayName("毛刺抖动未达到连续 N 次且随后回落时不误报")
    void transientSpikeDoesNotTriggerAlarm() {
        when(trendStore.findOnlineSnapshots())
            .thenReturn(List.of(onlineSnapshot("node-1:8080", T0, 0.90, 0.40)))
            .thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plusSeconds(60), 0.91, 0.40)))
            .thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plusSeconds(120), 0.60, 0.40)))
            .thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plusSeconds(180), 0.92, 0.40)));

        alertService.checkAlertsAt(T0);
        alertService.checkAlertsAt(T0.plusSeconds(60));
        alertService.checkAlertsAt(T0.plusSeconds(120));
        alertService.checkAlertsAt(T0.plusSeconds(180));

        verify(messageApi, never()).send(any());
    }

    @Test
    @DisplayName("连续 N 次超标触发一次告警，冷却期内收敛，回落至安全水位后发送恢复通知")
    void consecutiveBreachesTriggerCooldownAndRecovery() {
        // 连续 3 次 CPU 超过 85%
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0, 0.92, 0.40)));
        assertThat(alertService.checkAlertsAt(T0).thresholdAlarms()).isZero();
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(60)).thresholdAlarms()).isZero();
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(120)).thresholdAlarms()).isEqualTo(1);

        // 冷却期内（10 分钟后）持续超标不重复告警
        assertThat(alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(10))).thresholdAlarms()).isZero();

        // 回落到 82%（仍高于 80% 恢复阈值），不提前恢复
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plus(Duration.ofMinutes(12)), 0.82, 0.40)));
        assertThat(alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(12))).recoveryNotices()).isZero();

        // 冷却期满后（35 分钟后）再次超标，允许再次告警
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plus(Duration.ofMinutes(35)), 0.95, 0.40)));
        assertThat(alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(35))).thresholdAlarms()).isEqualTo(1);

        // 回落到 65%（低于 80% 恢复阈值），发送恢复通知
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plus(Duration.ofMinutes(36)), 0.65, 0.40)));
        assertThat(alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(36))).recoveryNotices()).isEqualTo(1);

        // 再次保持正常不再重复发恢复通知
        assertThat(alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(37))).recoveryNotices()).isZero();

        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi, times(3)).send(captor.capture());
        List<MessageSendCommandDTO> sent = captor.getAllValues();
        assertThat(sent.get(0).sceneCode()).isEqualTo(SysAlarmMessageSceneProvider.MONITOR_THRESHOLD_ALARM.code());
        assertThat(sent.get(1).sceneCode()).isEqualTo(SysAlarmMessageSceneProvider.MONITOR_THRESHOLD_ALARM.code());
        assertThat(sent.get(2).sceneCode()).isEqualTo(SysAlarmMessageSceneProvider.MONITOR_RECOVERED.code());
    }

    @Test
    @DisplayName("低流量周期请求数低于最小样本量时不触发错误率告警")
    void lowTrafficDoesNotTriggerErrorRateAlarm() {
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0, 0.30, 0.30)));
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(
            MonitorTrendPoint.builder().capturedAt(T0.toEpochMilli()).requestDelta(5.0).errorDelta(2.0).build()));

        for (int i = 0; i < 4; i++) {
            alertService.checkAlertsAt(T0.plusSeconds(i * 60L));
        }

        verify(messageApi, never()).send(any());
    }

    @Test
    @DisplayName("实例心跳超时失联触发失联告警，重新上线后发送恢复通知")
    void offlineInstanceTriggersDownAlarmAndRecoversOnline() {
        Instant lastOnline = T0.minusSeconds(200);
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of());
        when(trendStore.findKnownInstances()).thenReturn(Map.of("node-2:8080", lastOnline));

        MonitorAlertCheckSummary first = alertService.checkAlertsAt(T0);
        assertThat(first.instanceDownAlarms()).isEqualTo(1);

        // 冷却期内不再重复发失联告警
        assertThat(alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(5))).instanceDownAlarms()).isZero();

        // 实例恢复上线
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-2:8080", T0.plus(Duration.ofMinutes(6)), 0.20, 0.30)));
        MonitorAlertCheckSummary recovered = alertService.checkAlertsAt(T0.plus(Duration.ofMinutes(6)));
        assertThat(recovered.recoveryNotices()).isEqualTo(1);

        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi, times(2)).send(captor.capture());
        assertThat(captor.getAllValues().get(0).sceneCode()).isEqualTo(SysAlarmMessageSceneProvider.MONITOR_INSTANCE_DOWN.code());
        assertThat(captor.getAllValues().get(1).sceneCode()).isEqualTo(SysAlarmMessageSceneProvider.MONITOR_RECOVERED.code());
    }

    @Test
    @DisplayName("发送告警失败时不激活状态，恢复通知失败时保留激活态等待重试，冷却期内不重复自增写入")
    void sendFailureKeepsStateConsistentAndCooldownSkipsRedundantWrites() {
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0, 0.92, 0.40)));
        doThrow(new IllegalStateException("send failed")).when(messageApi).send(any());

        // 连续 3 次超标但第 3 次发送抛异常，active 保持 false
        alertService.checkAlertsAt(T0);
        alertService.checkAlertsAt(T0.plusSeconds(60));
        MonitorAlertCheckSummary failedSend = alertService.checkAlertsAt(T0.plusSeconds(120));
        assertThat(failedSend.thresholdAlarms()).isZero();
        String stateJsonAfterFail = String.valueOf(redisHashes
            .get(MonitorRedisKeys.alertStateKey("node-1:8080"))
            .get(MonitorAlertTarget.CPU.name()));
        SysMonitorAlertService.MetricAlertState failedState = JsonUtils.fromJson(
            stateJsonAfterFail, SysMonitorAlertService.MetricAlertState.class);
        assertThat(failedState.active()).isFalse();
        assertThat(failedState.lastAlertAtEpochMillis()).isNull();

        // 恢复发送正常后立即激活并记录告警时刻
        doAnswer(invocation -> null).when(messageApi).send(any());
        MonitorAlertCheckSummary okSend = alertService.checkAlertsAt(T0.plusSeconds(180));
        assertThat(okSend.thresholdAlarms()).isEqualTo(1);
        SysMonitorAlertService.MetricAlertState activeState = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey("node-1:8080"))
                .get(MonitorAlertTarget.CPU.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(activeState.active()).isTrue();
        assertThat(activeState.lastAlertAtEpochMillis()).isEqualTo(T0.plusSeconds(180).toEpochMilli());

        // 冷却期内不再递增 breachCount 或写入 Redis
        alertService.checkAlertsAt(T0.plusSeconds(240));
        alertService.checkAlertsAt(T0.plusSeconds(300));
        verify(redisClient, times(4)).hashPutAllAndExpire(
            org.mockito.ArgumentMatchers.eq(MonitorRedisKeys.alertStateKey("node-1:8080")),
            anyMap(), any(Duration.class));

        // 恢复通知抛异常时保留 active=true，下次巡检成功后再复位
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-1:8080", T0.plusSeconds(360), 0.60, 0.40)));
        doThrow(new IllegalStateException("recovery failed")).when(messageApi).send(any());
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(360)).recoveryNotices()).isZero();
        SysMonitorAlertService.MetricAlertState stillActive = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey("node-1:8080"))
                .get(MonitorAlertTarget.CPU.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(stillActive.active()).isTrue();

        doAnswer(invocation -> null).when(messageApi).send(any());
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(420)).recoveryNotices()).isEqualTo(1);
        SysMonitorAlertService.MetricAlertState resetState = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey("node-1:8080"))
                .get(MonitorAlertTarget.CPU.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(resetState.active()).isFalse();
    }

    @Test
    @DisplayName("错误率检查跳过同时间戳重复采样，5% 阈值按 2.5% 迟滞水位恢复，超长实例标识截断 bizKey")
    void errorRateSkipsDuplicateSampleUsesClampedHysteresisAndTruncatesBizKey() {
        String longInstanceId = "node-" + "x".repeat(220) + ":8080";
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot(longInstanceId, T0, 0.20, 0.20)));

        // 同一采样点连续查两次只计 1 次，防止 15 秒巡检误放大 60 秒采样
        MonitorTrendPoint sample1 = MonitorTrendPoint.builder()
            .capturedAt(T0.toEpochMilli()).requestDelta(100.0).errorDelta(8.0).build();
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(sample1));
        alertService.checkAlertsAt(T0);
        alertService.checkAlertsAt(T0.plusSeconds(15));
        SysMonitorAlertService.MetricAlertState afterDup = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey(longInstanceId))
                .get(MonitorAlertTarget.ERROR_RATE.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(afterDup.breachCount()).isEqualTo(1);
        assertThat(afterDup.lastSampledAtEpochMillis()).isEqualTo(T0.toEpochMilli());

        // 后续两个新采样点超标，触发第 3 次告警并验证 bizKey 不超 192
        MonitorTrendPoint sample2 = MonitorTrendPoint.builder()
            .capturedAt(T0.plusSeconds(60).toEpochMilli()).requestDelta(100.0).errorDelta(7.0).build();
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(sample2));
        alertService.checkAlertsAt(T0.plusSeconds(60));
        MonitorTrendPoint sample3 = MonitorTrendPoint.builder()
            .capturedAt(T0.plusSeconds(120).toEpochMilli()).requestDelta(100.0).errorDelta(6.0).build();
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(sample3));
        MonitorAlertCheckSummary fired = alertService.checkAlertsAt(T0.plusSeconds(120));
        assertThat(fired.thresholdAlarms()).isEqualTo(1);

        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(messageApi).send(captor.capture());
        assertThat(captor.getValue().bizKey().length()).isLessThanOrEqualTo(SysMessageService.BIZ_KEY_MAX);

        // 回落到 3.0%（高于 5% * 0.5 = 2.5% 恢复阈值）不提前恢复
        MonitorTrendPoint midSample = MonitorTrendPoint.builder()
            .capturedAt(T0.plusSeconds(180).toEpochMilli()).requestDelta(100.0).errorDelta(3.0).build();
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(midSample));
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(180)).recoveryNotices()).isZero();

        // 回落到 2.0%（低于 2.5% 恢复阈值）触发恢复通知
        MonitorTrendPoint lowSample = MonitorTrendPoint.builder()
            .capturedAt(T0.plusSeconds(240).toEpochMilli()).requestDelta(100.0).errorDelta(2.0).build();
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(lowSample));
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(240)).recoveryNotices()).isEqualTo(1);
    }

    @Test
    @DisplayName("旧版三字段状态 JSON 兼容反序列化且 lastSampledAtEpochMillis 为空")
    void legacyMetricAlertStateDeserializesCleanly() {
        SysMonitorAlertService.MetricAlertState state = JsonUtils.fromJson(
            "{\"breachCount\":2,\"active\":true,\"lastAlertAtEpochMillis\":1765008000000}",
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(state).isNotNull();
        assertThat(state.breachCount()).isEqualTo(2);
        assertThat(state.active()).isTrue();
        assertThat(state.lastSampledAtEpochMillis()).isNull();
    }

    @Test
    @DisplayName("实例健康检查连续异常后触发实例异常告警并保留空采样时间戳，恢复为 UP 后发送恢复通知")
    void instanceHealthBreachAndRecoveryPreservesNullSampledAt() {
        when(trendStore.findOnlineSnapshots())
            .thenReturn(List.of(snapshotWithHealth("node-health:8080", T0, "DOWN")))
            .thenReturn(List.of(snapshotWithHealth("node-health:8080", T0.plusSeconds(60), "DOWN")))
            .thenReturn(List.of(snapshotWithHealth("node-health:8080", T0.plusSeconds(120), "DOWN")))
            .thenReturn(List.of(snapshotWithHealth("node-health:8080", T0.plusSeconds(180), "UP")));

        assertThat(alertService.checkAlertsAt(T0).instanceDownAlarms()).isZero();
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(60)).instanceDownAlarms()).isZero();
        assertThat(alertService.checkAlertsAt(T0.plusSeconds(120)).instanceDownAlarms()).isEqualTo(1);

        SysMonitorAlertService.MetricAlertState activeState = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey("node-health:8080"))
                .get(MonitorAlertTarget.INSTANCE_HEALTH.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(activeState.active()).isTrue();
        assertThat(activeState.lastSampledAtEpochMillis()).isNull();

        assertThat(alertService.checkAlertsAt(T0.plusSeconds(180)).recoveryNotices()).isEqualTo(1);
        SysMonitorAlertService.MetricAlertState resetState = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey("node-health:8080"))
                .get(MonitorAlertTarget.INSTANCE_HEALTH.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(resetState.active()).isFalse();
        assertThat(resetState.breachCount()).isZero();
    }

    @Test
    @DisplayName("趋势指标恢复通知发送失败时保持激活态并推进最近采样时间戳")
    void recoveryFailureWithSampledTimestampAdvancesSampledAt() {
        when(trendStore.findOnlineSnapshots()).thenReturn(List.of(onlineSnapshot("node-err:8080", T0, 0.20, 0.20)));
        for (int i = 0; i < 3; i++) {
            Instant sampleTime = T0.plusSeconds(i * 60L);
            when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(
                MonitorTrendPoint.builder().capturedAt(sampleTime.toEpochMilli()).requestDelta(100.0).errorDelta(8.0).build()));
            alertService.checkAlertsAt(sampleTime);
        }

        // 恢复通知失败时维持 active=true 且记录新采样时间戳，避免同一低误差采样点重复重试
        Instant recoveryTime = T0.plusSeconds(180);
        when(trendStore.findLatestTrendPoint(anyString(), any(), any())).thenReturn(Optional.of(
            MonitorTrendPoint.builder().capturedAt(recoveryTime.toEpochMilli()).requestDelta(100.0).errorDelta(1.0).build()));
        doThrow(new IllegalStateException("recovery failed")).when(messageApi).send(any());

        assertThat(alertService.checkAlertsAt(recoveryTime).recoveryNotices()).isZero();
        SysMonitorAlertService.MetricAlertState stillActive = JsonUtils.fromJson(
            String.valueOf(redisHashes.get(MonitorRedisKeys.alertStateKey("node-err:8080"))
                .get(MonitorAlertTarget.ERROR_RATE.name())),
            SysMonitorAlertService.MetricAlertState.class);
        assertThat(stillActive.active()).isTrue();
        assertThat(stillActive.lastSampledAtEpochMillis()).isEqualTo(recoveryTime.toEpochMilli());
    }

    private static SysMonitorInstanceVO onlineSnapshot(String instanceId, Instant capturedAt,
                                                       double cpuRatio, double heapRatio) {
        return snapshotWithHealth(instanceId, capturedAt, "UP", cpuRatio, heapRatio);
    }

    private static SysMonitorInstanceVO snapshotWithHealth(String instanceId, Instant capturedAt, String healthStatus) {
        return snapshotWithHealth(instanceId, capturedAt, healthStatus, 0.20, 0.20);
    }

    private static SysMonitorInstanceVO snapshotWithHealth(String instanceId, Instant capturedAt, String healthStatus,
                                                           double cpuRatio, double heapRatio) {
        return SysMonitorInstanceVO.builder()
            .instanceId(instanceId)
            .capturedAt(capturedAt)
            .health(new SysMonitorInstanceVO.Health(healthStatus,
                List.of(new SysMonitorInstanceVO.HealthComponent("db", healthStatus))))
            .cpu(SysMonitorInstanceVO.Cpu.builder().systemUsage(cpuRatio).processUsage(cpuRatio / 2).build())
            .memory(SysMonitorInstanceVO.Memory.builder().heapUsed(heapRatio * 1000).heapMax(1000.0).build())
            .datasource(SysMonitorInstanceVO.Datasource.builder().active(2.0).max(20.0).build())
            .disk(new SysMonitorInstanceVO.Disk(1000.0, 500.0))
            .build();
    }
}
