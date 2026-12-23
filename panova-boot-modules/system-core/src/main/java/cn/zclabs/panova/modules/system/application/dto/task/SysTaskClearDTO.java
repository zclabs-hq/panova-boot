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
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * 批量清除已结束的任务
 *
 * @param ids 任务 ID，一次最多 100 个
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-22
 */
@Schema(name = "SysTaskClearDTO", description = "清除任务")
public record SysTaskClearDTO(
    @Schema(title = "任务 ID") @NotEmpty(message = "{task.validation.ids.required}")
    @Size(max = 100, message = "{task.validation.ids.size}") List<Long> ids
) {
}
