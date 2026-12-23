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
 * 消息投递队列的系统监控积压汇总
 *
 * @param pendingCount  待发送及发送中的投递积压数
 * @param failedLast24h 近 24 小时投递失败数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record MonitorMessageQueueSummary(long pendingCount, long failedLast24h) {

    /**
     * 全部为零的空汇总
     */
    public static final MonitorMessageQueueSummary EMPTY = new MonitorMessageQueueSummary(0L, 0L);
}
