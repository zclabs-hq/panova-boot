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

import jakarta.validation.constraints.NotBlank;

/**
 * 调度时间预览请求
 *
 * @param scheduleType 调度类型
 * @param scheduleConf 原生调度配置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
public record JobSchedulePreviewDTO(@NotBlank String scheduleType, String scheduleConf) {
}
