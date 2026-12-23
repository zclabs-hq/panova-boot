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
 * 任务错过计划执行时间时的处理策略，供契约枚举导出与字典同步使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
@ContractEnum(key = "job_misfire_strategy", dict = true)
public enum MisfireStrategyEnum {

    /**
     * 跳过已错过的计划执行
     */
    DO_NOTHING,

    /**
     * 立即补执行一次
     */
    FIRE_ONCE_NOW
}
