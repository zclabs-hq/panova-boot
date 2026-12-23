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
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.lock.DistributedLock;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorInstanceVO;
import cn.zclabs.panova.modules.system.domain.enums.MonitorAlertTarget;
import cn.zclabs.panova.modules.system.domain.model.MonitorAlertCheckSummary;
import cn.zclabs.panova.modules.system.domain.model.MonitorTrendPoint;
import cn.zclabs.panova.modules.system.domain.setting.MonitorAlertSetting;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAlarmMessageSceneProvider;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorRedisKeys;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorTrendStore;
import com.google.common.primitives.Doubles;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.*;
import java.util.function.IntPredicate;
import java.util.stream.Collectors;

import static cn.zclabs.panova.modules.system.infrastructure.message.scene.SysAlarmMessageSceneProvider.abbreviateVariable;

/**
 * 系统监控阈值巡检与实例失联告警服务
 * 用 Redis Hash 记录每个实例的连续超标次数、告警状态和上次通知时间
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SysMonitorAlertService {

    /**
     * 告警阈值与恢复阈值之间的最大差值，避免指标在阈值附近波动时反复通知
     */
    static final double HYSTERESIS_MARGIN_PERCENT = 5.0;

    /**
     * 查询最新趋势点计算单周期错误率时的回溯窗口
     */
    private static final Duration LATEST_TREND_LOOKBACK = Duration.ofMinutes(5);

    /**
     * 失联超过该时长视为已下线退役的旧实例，从已知实例集合中移除，避免无限重复告警
     */
    private static final Duration RETIRED_INSTANCE_TIMEOUT = Duration.ofHours(24);

    /**
     * 实例健康检查判定为正常的状态值
     */
    private static final String HEALTH_UP = "UP";

    /**
     * 实例健康检查判定为异常的状态值
     */
    private static final Set<String> HEALTH_ABNORMAL = Set.of("DOWN", "OUT_OF_SERVICE");

    /**
     * 实例失联告警的组件状态摘要
     */
    private static final String COMPONENT_OFFLINE = "OFFLINE";

    private final SysSettingValueService sysSettingValueService;
    private final SysMessageSceneService sysMessageSceneService;

    private final SysMessageApi sysMessageApi;

    private final MonitorTrendStore monitorTrendStore;
    private final RedisClient redisClient;

    /**
     * 在分布式锁保护下执行一轮全集群监控阈值与失联巡检，多实例部署时每轮只有一个实例执行
     *
     * @return {@link MonitorAlertCheckSummary} 本轮巡检摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @DistributedLock(key = "'" + MonitorRedisKeys.ALERT_CHECK_LOCK + "'", waitTime = 0, leaseTime = 50)
    public MonitorAlertCheckSummary checkAlerts() {
        return checkAlertsAt(Instant.now());
    }

    /**
     * 按指定检查时刻执行一轮巡检，供单元测试固定时间验证冷却期与失联超时
     *
     * @param now 当前检查时刻
     * @return {@link MonitorAlertCheckSummary} 本轮巡检摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    MonitorAlertCheckSummary checkAlertsAt(Instant now) {
        // 1. 读取平台告警策略，未开启时直接跳过
        MonitorAlertSetting policy = sysSettingValueService.getPlatformMonitorAlertSetting();
        if (!policy.enabled()) {
            return MonitorAlertCheckSummary.EMPTY;
        }

        // 2. 读取全部在线实例快照和近期活跃实例心跳记录
        List<SysMonitorInstanceVO> onlineSnapshots = monitorTrendStore.findOnlineSnapshots();
        Set<String> onlineIds = onlineSnapshots.stream()
            .map(SysMonitorInstanceVO::instanceId)
            .collect(Collectors.toSet());
        Map<String, Instant> knownInstances = monitorTrendStore.findKnownInstances();
        AlertCounters counters = new AlertCounters();

        // 3. 逐个检查在线实例的离线恢复、健康状态与资源、错误率阈值
        for (SysMonitorInstanceVO snapshot : onlineSnapshots) {
            checkOnlineInstance(snapshot, new InstanceCheck(snapshot.instanceId(), policy, now,
                loadAlertStates(snapshot.instanceId()), new LinkedHashMap<>(), counters));
        }

        // 4. 逐个检查已知但已不在在线列表中的实例是否超时失联
        knownInstances.entrySet().stream()
            .filter(entry -> !onlineIds.contains(entry.getKey()))
            .forEach(entry -> checkOfflineInstance(entry.getKey(), entry.getValue(), policy, now, counters));

        return new MonitorAlertCheckSummary(onlineSnapshots.size(), counters.thresholdAlarms,
            counters.instanceDownAlarms, counters.recoveryNotices);
    }

    /**
     * 检查单个在线实例：清理已恢复的失联状态、评估健康检查状态与各项资源阈值
     *
     * @param snapshot 在线实例快照
     * @param check    本实例本轮巡检上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void checkOnlineInstance(SysMonitorInstanceVO snapshot, InstanceCheck check) {
        MonitorAlertSetting policy = check.policy();

        // 1. 实例先前处于失联告警时，重新上线即发送恢复通知并复位状态
        if (check.state(MonitorAlertTarget.INSTANCE_OFFLINE).active()) {
            handleRecovery(check, MonitorAlertTarget.INSTANCE_OFFLINE, HEALTH_UP, null);
        }

        // 2. 检查实例 Actuator 健康状态
        evaluateInstanceHealth(snapshot, check);

        // 3. 检查 CPU、堆内存、数据库连接池和磁盘使用率阈值
        evaluatePercentMetric(check, MonitorAlertTarget.CPU, snapshot.systemCpuPercent(), policy.cpuThresholdPercent());
        evaluatePercentMetric(check, MonitorAlertTarget.HEAP, snapshot.heapUsagePercent(),
            policy.heapThresholdPercent());
        evaluatePercentMetric(check, MonitorAlertTarget.DB_POOL, snapshot.dbPoolUsagePercent(),
            policy.dbPoolUsageThresholdPercent());
        evaluatePercentMetric(check, MonitorAlertTarget.DISK, snapshot.diskUsagePercent(),
            policy.diskUsageThresholdPercent());

        // 4. 结合最新趋势点检查单周期 HTTP 5xx 错误率，样本量达到下限才判定超标
        evaluateErrorRate(check);

        persistDirtyStates(check.instanceId(), check.dirtyFields());
    }

    /**
     * 检查在线实例的健康检查状态（UP / DOWN / OUT_OF_SERVICE）
     *
     * @param snapshot 在线实例快照
     * @param check    本实例本轮巡检上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void evaluateInstanceHealth(SysMonitorInstanceVO snapshot, InstanceCheck check) {
        SysMonitorInstanceVO.Health health = snapshot.health();
        if (health == null || StringUtils.isBlank(health.status())) {
            return;
        }
        String status = health.status().toUpperCase(Locale.ROOT);
        MonitorAlertTarget target = MonitorAlertTarget.INSTANCE_HEALTH;
        MetricAlertState current = check.state(target);

        // 1. 仅在异常状态持续达标且允许发送告警时触发通知，冷却期内不再重复写状态
        if (HEALTH_ABNORMAL.contains(status)) {
            recordBreach(check, target, null, _ -> {
                Instant lastOnlineAt = Objects.requireNonNullElse(snapshot.capturedAt(), check.now());
                return sendInstanceDownAlarm(check.instanceId(), target, lastOnlineAt,
                    formatComponentStatus(health), check.now(), check.counters());
            });
            return;
        }

        // 2. 健康恢复为 UP 时发送恢复通知并复位状态；发送异常时维持激活态以便重试
        if (HEALTH_UP.equals(status)) {
            handleRecovery(check, target, HEALTH_UP, null);
        }

        // 3. 其余未知或过渡状态保持现有告警状态不变
    }

    /**
     * 检查单个百分比指标，连续超标达到指定次数后告警，冷却期内暂停重复通知，降至恢复阈值时按配置通知
     *
     * @param check     本实例本轮巡检上下文
     * @param target    检查项
     * @param value     当前百分比值，为空时跳过
     * @param threshold 告警阈值百分比
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void evaluatePercentMetric(InstanceCheck check, MonitorAlertTarget target, Double value, int threshold) {
        evaluatePercentMetric(check, target, value, threshold, null);
    }

    /**
     * 评估单个百分比指标并可选记录趋势采样时间戳，避免同一趋势点被多次计数
     *
     * @param check                本实例本轮巡检上下文
     * @param target               检查项
     * @param value                当前百分比值，为空时跳过
     * @param threshold            告警阈值百分比
     * @param sampledAtEpochMillis 本次依据的趋势采样毫秒时间戳，非趋势指标为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void evaluatePercentMetric(InstanceCheck check, MonitorAlertTarget target, Double value, int threshold,
                                       Long sampledAtEpochMillis) {
        if (value == null) {
            return;
        }

        // 1. 达到告警阈值时累计连续超标次数，已告警的指标在冷却期内跳过
        if (value >= threshold) {
            recordBreach(check, target, sampledAtEpochMillis, nextCount ->
                sendThresholdAlarm(check, target, formatPercent(value), formatPercent(threshold), nextCount));
            return;
        }

        // 2. 降至恢复阈值时按配置发送恢复通知，发送失败则保留告警状态
        double margin = Math.min(HYSTERESIS_MARGIN_PERCENT, threshold * 0.5);
        double recoveryWatermark = Math.max(0.0, threshold - margin);
        if (value <= recoveryWatermark) {
            handleRecovery(check, target, formatPercent(value), sampledAtEpochMillis);
            return;
        }

        // 3. 指标介于恢复阈值和告警阈值之间时，清除尚未触发告警的连续计数，已触发的告警继续保留
        clearInactiveBreach(check, target);
    }

    /**
     * 结合 Redis 最新趋势点评估单周期 HTTP 5xx 错误率，低流量样本量不足时不误报
     *
     * @param check 本实例本轮巡检上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void evaluateErrorRate(InstanceCheck check) {
        // 1. 读取最近趋势采样点并过滤重复采样，避免同一周期内多次计数
        Optional<MonitorTrendPoint> latestOptional = monitorTrendStore.findLatestTrendPoint(check.instanceId(),
            check.now().minus(LATEST_TREND_LOOKBACK), check.now());
        if (latestOptional.isEmpty()) {
            return;
        }
        MonitorTrendPoint latest = latestOptional.get();
        MonitorAlertTarget target = MonitorAlertTarget.ERROR_RATE;
        MetricAlertState current = check.state(target);
        long sampledAt = latest.capturedAt();
        if (current.lastSampledAtEpochMillis() != null && current.lastSampledAtEpochMillis() > 0L
            && sampledAt <= current.lastSampledAtEpochMillis()) {
            return;
        }
        Double requestDelta = latest.requestDelta();
        Double errorDelta = latest.errorDelta();
        if (requestDelta == null || errorDelta == null) {
            return;
        }

        // 2. 低流量周期不累计超标，先前已告警且本周期零错误时触发恢复通知
        if (requestDelta < check.policy().errorRateMinRequests()) {
            if (current.active() && errorDelta == 0.0) {
                handleRecovery(check, target, formatPercent(0.0), sampledAt);
            } else {
                clearInactiveBreach(check, target);
            }
            return;
        }

        // 3. 计算单周期错误率并委托百分比评估逻辑推进状态
        double errorRatePercent = Doubles.constrainToRange(errorDelta / requestDelta * 100.0, 0.0, 100.0);
        evaluatePercentMetric(check, target, errorRatePercent, check.policy().errorRateThresholdPercent(), sampledAt);
    }

    /**
     * 记录一次连续超标，在未激活或冷却期满时累加次数并触发告警，冷却期内直接跳过
     *
     * @param check                本实例本轮巡检上下文
     * @param target               检查项
     * @param sampledAtEpochMillis 本次依据的趋势采样毫秒时间戳，非趋势指标为空
     * @param alarmSender          告警发送回调，入参为本次累加后的连续超标次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void recordBreach(InstanceCheck check, MonitorAlertTarget target, Long sampledAtEpochMillis,
                              IntPredicate alarmSender) {
        MetricAlertState current = check.state(target);
        if (current.active() && !canSendAlert(current, check.policy(), check.now())) {
            return;
        }
        int nextCount = current.breachCount() + 1;
        Long nextSampledAt = ObjectUtils.getIfNull(sampledAtEpochMillis, current::lastSampledAtEpochMillis);
        if (nextCount >= check.policy().consecutiveBreaches() && canSendAlert(current, check.policy(), check.now())) {
            if (alarmSender.test(nextCount)) {
                check.update(target, new MetricAlertState(nextCount, true, check.now().toEpochMilli(), nextSampledAt));
            } else {
                int cappedCount = Math.min(nextCount, check.policy().consecutiveBreaches());
                if (cappedCount != current.breachCount()
                    || !Objects.equals(nextSampledAt, current.lastSampledAtEpochMillis())) {
                    check.update(target, new MetricAlertState(cappedCount, current.active(),
                        current.lastAlertAtEpochMillis(), nextSampledAt));
                }
            }
        } else {
            check.update(target, new MetricAlertState(nextCount, current.active(),
                current.lastAlertAtEpochMillis(), nextSampledAt));
        }
    }

    /**
     * 处理指标恢复：按策略发送恢复通知，成功或未激活时复位状态，发送失败时保留激活态等待重试
     *
     * @param check                本实例本轮巡检上下文
     * @param target               检查项
     * @param displayValue         恢复通知展示的当前值文本
     * @param sampledAtEpochMillis 本次依据的趋势采样毫秒时间戳，非趋势指标为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void handleRecovery(InstanceCheck check, MonitorAlertTarget target, String displayValue,
                                Long sampledAtEpochMillis) {
        MetricAlertState current = check.state(target);
        boolean canReset = !current.active() || !check.policy().notifyOnRecovery()
            || sendRecoveryNotice(check, target, displayValue);
        if (canReset && (current.active() || current.breachCount() > 0 || current.lastSampledAtEpochMillis() != null)) {
            check.reset(target);
        } else if (!canReset && sampledAtEpochMillis != null) {
            check.update(target, new MetricAlertState(current.breachCount(), true,
                current.lastAlertAtEpochMillis(), sampledAtEpochMillis));
        }
    }

    /**
     * 清除尚未激活告警的连续超标计数或采样时间戳，已激活告警保持不变
     *
     * @param check  本实例本轮巡检上下文
     * @param target 检查项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void clearInactiveBreach(InstanceCheck check, MonitorAlertTarget target) {
        MetricAlertState current = check.state(target);
        if (!current.active() && (current.breachCount() > 0 || current.lastSampledAtEpochMillis() != null)) {
            check.reset(target);
        }
    }

    /**
     * 检查近期活跃但当前已不在在线列表中的实例是否心跳失联
     *
     * @param instanceId   实例标识
     * @param lastOnlineAt 最后心跳时间
     * @param policy       告警策略
     * @param now          当前时刻
     * @param counters     告警计数汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void checkOfflineInstance(String instanceId, Instant lastOnlineAt, MonitorAlertSetting policy, Instant now,
                                      AlertCounters counters) {
        Duration offlineDuration = Duration.between(lastOnlineAt, now);
        if (offlineDuration.getSeconds() < policy.instanceOfflineSeconds()) {
            return;
        }

        // 下线超过 24 小时的旧容器从已知实例列表中移除，避免退役实例持续产生告警
        if (offlineDuration.compareTo(RETIRED_INSTANCE_TIMEOUT) >= 0) {
            monitorTrendStore.removeKnownInstance(instanceId);
            return;
        }

        MonitorAlertTarget target = MonitorAlertTarget.INSTANCE_OFFLINE;
        MetricAlertState current = loadAlertStates(instanceId).getOrDefault(target.name(), MetricAlertState.IDLE);
        if (canSendAlert(current, policy, now)
            && sendInstanceDownAlarm(instanceId, target, lastOnlineAt, COMPONENT_OFFLINE, now, counters)) {
            persistDirtyStates(instanceId, Map.of(target.name(),
                encodeState(new MetricAlertState(current.breachCount() + 1, true, now.toEpochMilli(), null))));
        }
    }

    /**
     * 发送指标超阈值告警消息，场景停用或发送异常时不中断后续巡检
     *
     * @param check          本实例本轮巡检上下文
     * @param target         超标的检查项
     * @param currentValue   当前值文本
     * @param thresholdValue 阈值文本
     * @param breachMinutes  连续超标周期数
     * @return {@code boolean} 告警成功提交到消息中心返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private boolean sendThresholdAlarm(InstanceCheck check, MonitorAlertTarget target, String currentValue,
                                       String thresholdValue, int breachMinutes) {
        MessageSceneDefinition scene = SysAlarmMessageSceneProvider.MONITOR_THRESHOLD_ALARM;
        MessageSendCommandDTO command = MessageSendCommandDTO.of(scene)
            .bizKey(buildBizKey("monitor-threshold", check.instanceId(), target, check.now()))
            .variable("instanceId", abbreviateVariable(check.instanceId(), SysAlarmMessageSceneProvider.INSTANCE_ID_MAX_LENGTH))
            .variable("metricName", target)
            .variable("currentValue", abbreviateVariable(currentValue, SysAlarmMessageSceneProvider.MONITOR_VALUE_MAX_LENGTH))
            .variable("thresholdValue", abbreviateVariable(thresholdValue, SysAlarmMessageSceneProvider.MONITOR_VALUE_MAX_LENGTH))
            .variable("breachMinutes", breachMinutes)
            .variable("occurredAt", check.now());
        if (dispatchAlarm(scene, command) == DispatchOutcome.SENT) {
            check.counters().thresholdAlarms++;
            return true;
        }
        return false;
    }

    /**
     * 发送实例失联或健康检查异常告警消息
     *
     * @param instanceId      实例标识
     * @param reason          异常原因，只会是健康检查异常或心跳失联
     * @param lastOnlineAt    最后在线时间
     * @param componentStatus 组件状态摘要
     * @param occurredAt      触发时刻
     * @param counters        告警计数汇总
     * @return {@code boolean} 告警成功提交到消息中心返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private boolean sendInstanceDownAlarm(String instanceId, MonitorAlertTarget reason, Instant lastOnlineAt,
                                          String componentStatus, Instant occurredAt, AlertCounters counters) {
        MessageSceneDefinition scene = SysAlarmMessageSceneProvider.MONITOR_INSTANCE_DOWN;
        MessageSendCommandDTO command = MessageSendCommandDTO.of(scene)
            .bizKey(buildBizKey("monitor-instance-down", instanceId, null, occurredAt))
            .variable("instanceId", abbreviateVariable(instanceId, SysAlarmMessageSceneProvider.INSTANCE_ID_MAX_LENGTH))
            .variable("reason", reason)
            .variable("lastOnlineAt", lastOnlineAt)
            .variable("componentStatus",
                abbreviateVariable(componentStatus, SysAlarmMessageSceneProvider.MONITOR_COMPONENT_STATUS_MAX_LENGTH))
            .variable("occurredAt", occurredAt);
        if (dispatchAlarm(scene, command) == DispatchOutcome.SENT) {
            counters.instanceDownAlarms++;
            return true;
        }
        return false;
    }

    /**
     * 发送监控告警恢复通知消息
     *
     * @param check        本实例本轮巡检上下文
     * @param target       已恢复的检查项
     * @param currentValue 恢复后的取值
     * @return {@code boolean} 发送成功或恢复场景未开启返回 true；发送过程抛出异常时返回 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private boolean sendRecoveryNotice(InstanceCheck check, MonitorAlertTarget target, String currentValue) {
        MessageSceneDefinition scene = SysAlarmMessageSceneProvider.MONITOR_RECOVERED;
        MessageSendCommandDTO command = MessageSendCommandDTO.of(scene)
            .bizKey(buildBizKey("monitor-recovered", check.instanceId(), target, check.now()))
            .variable("instanceId", abbreviateVariable(check.instanceId(), SysAlarmMessageSceneProvider.INSTANCE_ID_MAX_LENGTH))
            .variable("alertTarget", target)
            .variable("currentValue", abbreviateVariable(currentValue, SysAlarmMessageSceneProvider.MONITOR_VALUE_MAX_LENGTH))
            .variable("recoveredAt", check.now());
        DispatchOutcome outcome = dispatchAlarm(scene, command);
        if (outcome == DispatchOutcome.SENT) {
            check.counters().recoveryNotices++;
            return true;
        }
        return outcome == DispatchOutcome.SCENE_DISABLED;
    }

    /**
     * 校验告警场景启用状态并提交到消息中心，单条发送失败仅记录日志
     *
     * @param scene   消息场景定义
     * @param command 发送命令
     * @return {@link DispatchOutcome} 提交结果，区分已提交、场景停用及发送异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private DispatchOutcome dispatchAlarm(MessageSceneDefinition scene, MessageSendCommandDTO command) {
        try {
            if (!sysMessageSceneService.getRuntimeScene(scene.code()).enabled()) {
                return DispatchOutcome.SCENE_DISABLED;
            }
            sysMessageApi.send(command);
            return DispatchOutcome.SENT;
        } catch (RuntimeException ex) {
            log.warn("监控告警消息发送失败: scene={}, bizKey={}, errorType={}",
                scene.code(), command.bizKey(), ex.getClass().getSimpleName(), ex);
            return DispatchOutcome.FAILED;
        }
    }

    /**
     * 组装长度不超过消息业务键上限 {@code BIZ_KEY_MAX} 的监控告警业务键，超长实例标识截断并附带摘要后缀
     *
     * @param prefix     业务键前缀
     * @param instanceId 实例标识
     * @param target     监控检查项，实例级告警为空
     * @param occurredAt 告警触发时刻
     * @return {@link String} 不超长的业务键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static String buildBizKey(String prefix, String instanceId, MonitorAlertTarget target, Instant occurredAt) {
        String targetPart = target == null ? Chars.EMPTY : Chars.COLON + target.name();
        String timestampPart = Chars.COLON + occurredAt.toEpochMilli();
        int maxInstanceLength = Math.max(1,
            SysMessageService.BIZ_KEY_MAX - prefix.length() - 1 - targetPart.length() - timestampPart.length());
        String safeInstanceId = StringUtils.defaultIfBlank(instanceId, Chars.PLACEHOLDER);
        if (safeInstanceId.length() > maxInstanceLength) {
            if (maxInstanceLength > 10) {
                String digest = HashUtils.sha256Hex(safeInstanceId).substring(0, 8);
                safeInstanceId = safeInstanceId.substring(0, maxInstanceLength - 9) + Chars.HYPHEN + digest;
            } else {
                safeInstanceId = StringUtils.left(safeInstanceId, maxInstanceLength);
            }
        }
        return prefix + Chars.COLON + safeInstanceId + targetPart + timestampPart;
    }

    /**
     * 读取实例全部告警状态 Hash 字段
     *
     * @param instanceId 实例标识
     * @return {@link Map} 指标键到状态对象的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private Map<String, MetricAlertState> loadAlertStates(String instanceId) {
        Map<Object, Object> raw = redisClient.hashGetAll(MonitorRedisKeys.alertStateKey(instanceId));
        if (ObjectUtils.isEmpty(raw)) {
            return Map.of();
        }
        return raw.entrySet().stream()
            .filter(entry -> entry.getKey() != null && entry.getValue() != null)
            .map(entry -> new AbstractMap.SimpleEntry<>(entry.getKey().toString(),
                JsonUtils.fromJson(entry.getValue().toString(), MetricAlertState.class)))
            .filter(entry -> entry.getValue() != null)
            .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue, (first, second) -> second, HashMap::new));
    }

    /**
     * 仅在状态发生变化时回写 Redis Hash 并续期
     *
     * @param instanceId  实例标识
     * @param dirtyFields 发生变化的字段与序列化值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private void persistDirtyStates(String instanceId, Map<String, String> dirtyFields) {
        if (dirtyFields.isEmpty()) {
            return;
        }
        redisClient.hashPutAllAndExpire(MonitorRedisKeys.alertStateKey(instanceId), dirtyFields,
            MonitorRedisKeys.ALERT_STATE_TTL);
    }

    /**
     * 判断当前是否允许发送告警：尚未激活或距离上次告警已满冷却期
     *
     * @param state  当前指标告警状态
     * @param policy 告警策略
     * @param now    当前时刻
     * @return {@code boolean} 允许发送时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static boolean canSendAlert(MetricAlertState state, MonitorAlertSetting policy, Instant now) {
        if (!state.active() || state.lastAlertAtEpochMillis() == null) {
            return true;
        }
        long cooldownMillis = Duration.ofMinutes(policy.cooldownMinutes()).toMillis();
        return now.toEpochMilli() - state.lastAlertAtEpochMillis() >= cooldownMillis;
    }

    /**
     * 序列化指标告警状态
     *
     * @param state 状态对象
     * @return {@link String} JSON 文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static String encodeState(MetricAlertState state) {
        return Objects.requireNonNullElse(JsonUtils.toJson(state), Chars.EMPTY);
    }

    /**
     * 格式化百分比显示，保留一位小数
     *
     * @param percent 百分比数值
     * @return {@link String} 百分比文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static String formatPercent(double percent) {
        return String.format(Locale.ROOT, "%.1f%%", percent);
    }

    /**
     * 将健康检查组件列表格式化为紧凑摘要文本
     *
     * @param health 健康状态
     * @return {@link String} 组件状态摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static String formatComponentStatus(SysMonitorInstanceVO.Health health) {
        if (ObjectUtils.isEmpty(health.components())) {
            return StringUtils.defaultIfBlank(health.status(), Chars.PLACEHOLDER);
        }
        return health.components().stream()
            .map(component -> "%s=%s".formatted(component.name(), component.status()))
            .collect(Collectors.joining(Chars.COMMA_SPACE));
    }

    /**
     * 保存在 Redis Hash 中的单个指标告警状态
     *
     * @param breachCount              当前连续超标次数
     * @param active                   告警是否处于激活态
     * @param lastAlertAtEpochMillis   上次发送告警的 UTC 毫秒时间戳，未发过时为空
     * @param lastSampledAtEpochMillis 最近一次参与判定的趋势采样毫秒时间戳，非趋势指标或历史数据为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public record MetricAlertState(int breachCount, boolean active, Long lastAlertAtEpochMillis,
                                   Long lastSampledAtEpochMillis) {

        /**
         * 初始空闲状态
         */
        static final MetricAlertState IDLE = new MetricAlertState(0, false, null, null);
    }

    /**
     * 告警消息提交结果，区分提交成功、场景停用与发送异常
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private enum DispatchOutcome {

        /**
         * 场景已开启且成功提交到消息中心
         */
        SENT,

        /**
         * 对应通知场景未启用
         */
        SCENE_DISABLED,

        /**
         * 校验或提交过程抛出异常
         */
        FAILED
    }

    /**
     * 单个实例在一轮巡检中的上下文，集中保存策略、时刻、已读出的告警状态与待回写字段
     *
     * @param instanceId  实例标识
     * @param policy      告警策略
     * @param now         本轮检查时刻
     * @param states      已读出的告警状态，键为 {@link MonitorAlertTarget#name()}
     * @param dirtyFields 待回写的状态字段与序列化值
     * @param counters    本轮告警计数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private record InstanceCheck(String instanceId, MonitorAlertSetting policy, Instant now,
                                 Map<String, MetricAlertState> states, Map<String, String> dirtyFields,
                                 AlertCounters counters) {

        /**
         * 读取检查项当前状态，没有记录时视为空闲
         *
         * @param target 检查项
         * @return {@link MetricAlertState} 当前状态
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        private MetricAlertState state(MonitorAlertTarget target) {
            return states.getOrDefault(target.name(), MetricAlertState.IDLE);
        }

        /**
         * 记下检查项的新状态，本轮结束后一次回写
         *
         * @param target 检查项
         * @param state  新状态
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        private void update(MonitorAlertTarget target, MetricAlertState state) {
            dirtyFields.put(target.name(), encodeState(state));
        }

        /**
         * 把检查项复位为空闲
         *
         * @param target 检查项
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        private void reset(MonitorAlertTarget target) {
            update(target, MetricAlertState.IDLE);
        }
    }

    /**
     * 单轮巡检过程中的可变计数器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    private static final class AlertCounters {

        /**
         * 本轮触发的阈值告警数
         */
        private int thresholdAlarms;

        /**
         * 本轮触发的实例异常/失联告警数
         */
        private int instanceDownAlarms;

        /**
         * 本轮发送的恢复通知数
         */
        private int recoveryNotices;
    }
}
