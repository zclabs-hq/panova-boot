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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 系统监控告警策略结果
 *
 * @param enabled                     是否开启系统监控自动告警
 * @param cpuThresholdPercent         系统 CPU 使用率告警阈值百分比
 * @param heapThresholdPercent        JVM 堆内存使用率告警阈值百分比
 * @param dbPoolUsageThresholdPercent 数据库连接池使用率告警阈值百分比
 * @param diskUsageThresholdPercent   工作目录磁盘使用率告警阈值百分比
 * @param errorRateThresholdPercent   单周期 HTTP 5xx 错误率告警阈值百分比
 * @param errorRateMinRequests        判定错误率告警所需的单周期最小请求数
 * @param consecutiveBreaches         连续超标次数
 * @param cooldownMinutes             告警冷却分钟数
 * @param instanceOfflineSeconds      实例心跳失联判定秒数
 * @param notifyOnRecovery            恢复后是否发送恢复通知
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Schema(title = "监控告警策略结果", description = "接口返回的系统监控告警策略。")
public record SysMonitorAlertSettingVO(
    boolean enabled,
    int cpuThresholdPercent,
    int heapThresholdPercent,
    int dbPoolUsageThresholdPercent,
    int diskUsageThresholdPercent,
    int errorRateThresholdPercent,
    int errorRateMinRequests,
    int consecutiveBreaches,
    int cooldownMinutes,
    int instanceOfflineSeconds,
    boolean notifyOnRecovery) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4928173645019283746L;
}
