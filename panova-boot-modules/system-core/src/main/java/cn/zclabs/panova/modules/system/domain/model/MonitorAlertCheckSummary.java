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

package cn.zclabs.panova.modules.system.domain.model;

/**
 * 单轮系统监控告警巡检的执行摘要
 *
 * @param checkedInstances   本轮检查的在线实例数
 * @param thresholdAlarms    本轮触发的指标超阈值告警数
 * @param instanceDownAlarms 本轮触发的实例失联或健康异常告警数
 * @param recoveryNotices    本轮发送的告警恢复通知数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record MonitorAlertCheckSummary(int checkedInstances, int thresholdAlarms,
                                       int instanceDownAlarms, int recoveryNotices) {

    /**
     * 策略关闭或跳过巡检时的空摘要
     */
    public static final MonitorAlertCheckSummary EMPTY = new MonitorAlertCheckSummary(0, 0, 0, 0);
}
