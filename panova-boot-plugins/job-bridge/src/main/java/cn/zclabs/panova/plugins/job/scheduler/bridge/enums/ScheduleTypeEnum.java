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
 * 任务的自动调度方式，供契约枚举导出与字典同步使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
@ContractEnum(key = "job_schedule_type", dict = true)
public enum ScheduleTypeEnum {

    /**
     * 不安排后续触发
     */
    NONE,

    /**
     * 按 Cron 表达式调度
     */
    CRON,

    /**
     * 按固定间隔调度
     */
    FIX_RATE
}
