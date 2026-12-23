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

package cn.zclabs.panova.modules.system.application.dto.task;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;

/**
 * 按 ID 操作一个任务
 *
 * @param id 任务 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Schema(name = "SysTaskIdDTO", description = "任务 ID")
public record SysTaskIdDTO(
    @Schema(title = "任务 ID") @NotNull(message = "{task.validation.id.required}") Long id
) {
}
