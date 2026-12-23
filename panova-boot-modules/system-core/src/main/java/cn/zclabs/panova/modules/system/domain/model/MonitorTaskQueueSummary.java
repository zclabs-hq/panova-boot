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
 * 后台异步任务队列的系统监控汇总
 *
 * @param pendingCount  排队等待中的任务数
 * @param runningCount  正在执行中的任务数
 * @param failedLast24h 近 24 小时执行失败的任务数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record MonitorTaskQueueSummary(long pendingCount, long runningCount, long failedLast24h) {

    /**
     * 全部为零的空汇总
     */
    public static final MonitorTaskQueueSummary EMPTY = new MonitorTaskQueueSummary(0L, 0L, 0L);
}
