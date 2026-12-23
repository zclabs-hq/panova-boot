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

package cn.zclabs.panova.plugins.job.scheduler.bridge.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 选择任务执行器的路由策略，供契约枚举导出与字典同步使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
@ContractEnum(key = "job_route_strategy", dict = true)
public enum ExecutorRouteStrategyEnum {

    /**
     * 使用第一个执行器地址
     */
    FIRST,

    /**
     * 使用最后一个执行器地址
     */
    LAST,

    /**
     * 按任务轮询执行器地址
     */
    ROUND,

    /**
     * 随机选择执行器地址
     */
    RANDOM,

    /**
     * 按任务 ID 使用一致性哈希
     */
    CONSISTENT_HASH,

    /**
     * 选择使用次数最少的地址
     */
    LEAST_FREQUENTLY_USED,

    /**
     * 选择最久未使用的地址
     */
    LEAST_RECENTLY_USED,

    /**
     * 按顺序探测可用地址
     */
    FAILOVER,

    /**
     * 选择当前空闲的地址
     */
    BUSYOVER,

    /**
     * 向分组中全部执行器广播
     */
    SHARDING_BROADCAST
}
