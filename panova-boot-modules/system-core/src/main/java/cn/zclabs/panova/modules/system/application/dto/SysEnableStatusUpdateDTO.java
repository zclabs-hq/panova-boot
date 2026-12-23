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

package cn.zclabs.panova.modules.system.application.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 启用 / 禁用状态更新请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@Getter
@Setter
@Schema(title = "启用/禁用状态更新请求", description = "用于提交启用/禁用状态的更新信息。")
public class SysEnableStatusUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6689275616985560917L;

    /**
     * 目标状态：0-禁用 1-启用
     */
    @NotNull(message = "{common.validation.status.required}")
    @Schema(title = "目标状态", description = "目标状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
