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

package cn.zclabs.panova.plugins.job.scheduler.bridge.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 执行记录清理条件
 *
 * @param jobGroup 执行器分组 ID
 * @param jobId    任务 ID
 * @param type     原生清理策略，1–4 按时间、5–8 按条数、9 为全部
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobExecutionClearDTO(@NotNull @Min(0) Integer jobGroup, @NotNull @Min(0) Integer jobId,
                                   @NotNull @Min(1) Integer type) {
}
