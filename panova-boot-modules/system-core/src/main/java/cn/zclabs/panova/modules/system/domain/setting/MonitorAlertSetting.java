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

package cn.zclabs.panova.modules.system.domain.setting;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 系统监控阈值与实例失联告警策略，对应 {@code system.monitor_alert_policy}
 * 全部字段仅平台维护，控制巡检开关、各资源阈值、连续超标次数、冷却期、失联判定和恢复通知
 *
 * @param enabled                     是否开启系统监控自动告警
 * @param cpuThresholdPercent         系统 CPU 使用率告警阈值百分比，10 到 100
 * @param heapThresholdPercent        JVM 堆内存使用率告警阈值百分比，10 到 100
 * @param dbPoolUsageThresholdPercent 数据库连接池使用率告警阈值百分比，10 到 100
 * @param diskUsageThresholdPercent   工作目录磁盘使用率告警阈值百分比，10 到 100
 * @param errorRateThresholdPercent   单周期 HTTP 5xx 错误率告警阈值百分比，1 到 100
 * @param errorRateMinRequests        判定错误率告警所需的单周期最小请求数，避免低流量偶发误报
 * @param consecutiveBreaches         连续超标达到此次数后触发告警，用于避免短暂超标触发告警
 * @param cooldownMinutes             同实例同指标两次告警之间的冷却分钟数
 * @param instanceOfflineSeconds      实例心跳超时秒数，超过后判定为失联
 * @param notifyOnRecovery            指标回落或实例恢复在线后是否发送恢复通知
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record MonitorAlertSetting(
    boolean enabled,
    @Min(10) @Max(100) int cpuThresholdPercent,
    @Min(10) @Max(100) int heapThresholdPercent,
    @Min(10) @Max(100) int dbPoolUsageThresholdPercent,
    @Min(10) @Max(100) int diskUsageThresholdPercent,
    @Min(1) @Max(100) int errorRateThresholdPercent,
    @Min(1) @Max(100_000) int errorRateMinRequests,
    @Min(1) @Max(30) int consecutiveBreaches,
    @Min(1) @Max(1440) int cooldownMinutes,
    @Min(30) @Max(3600) int instanceOfflineSeconds,
    boolean notifyOnRecovery) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "system.monitor_alert_policy";

    /**
     * 代码内置默认策略：默认关闭，配置告警接收人后再由平台管理员手动开启
     *
     * @return {@link MonitorAlertSetting} 默认监控告警策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MonitorAlertSetting defaultSetting() {
        return new MonitorAlertSetting(false, 85, 85, 80, 90, 5, 20, 3, 30, 180, true);
    }
}
