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
import lombok.Getter;

/**
 * 任务自动调度的启停状态，供契约枚举导出与字典同步使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
@Getter
@ContractEnum(key = "job_trigger_status", code = "value", dict = true)
public enum TriggerStatus {

    /**
     * 未指定状态，列表查询传入时不按状态筛选
     */
    UNSPECIFIED(-1, "unspecified"),

    /**
     * 停止自动调度
     */
    STOPPED(0, "stopped"),

    /**
     * 启用自动调度
     */
    RUNNING(1, "running");

    /**
     * 状态数值
     */
    private final int value;

    /**
     * 状态说明
     */
    private final String desc;

    /**
     * 关联调度启停状态的存储数值和说明
     *
     * @param value 状态值
     * @param desc  状态说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-11
     */
    TriggerStatus(int value, String desc) {
        this.value = value;
        this.desc = desc;
    }
}
