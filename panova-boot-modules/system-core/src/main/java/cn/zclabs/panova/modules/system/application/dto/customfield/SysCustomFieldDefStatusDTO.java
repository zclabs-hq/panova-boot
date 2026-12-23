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

package cn.zclabs.panova.modules.system.application.dto.customfield;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;

/**
 * 切换自定义字段启用状态请求
 *
 * @param status  目标状态，0 停用，1 启用
 * @param version 打开页面或列表时读取的乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "更新自定义字段状态", description = "按预期版本号启用或停用指定自定义字段。")
public record SysCustomFieldDefStatusDTO(
    @NotNull(message = "{common.validation.status.required}")
    @Schema(title = "状态", description = "0 停用，1 启用。", example = "0")
    Integer status,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "字段定义的乐观锁版本号。", example = "0")
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4918273645501928376L;
}
