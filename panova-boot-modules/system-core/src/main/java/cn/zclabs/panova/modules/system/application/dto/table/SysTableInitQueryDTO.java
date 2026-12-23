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

package cn.zclabs.panova.modules.system.application.dto.table;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/**
 * 统一表格初始化查询请求
 *
 * @param tableKey 稳定的表格标识
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "表格初始化请求", description = "按稳定表格标识读取布局、筛选、字段权限与自定义字段。")
public record SysTableInitQueryDTO(
    @NotBlank(message = "{system.table-filter.validation.table-key.read.required}")
    @Size(max = 128, message = "{system.table-filter.validation.table-key.query.max-length}")
    @Schema(title = "表格标识", description = "不拼接租户、角色或查询条件的稳定表格标识。", example = "workspace.sales.order")
    String tableKey
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5841297304168259031L;
}
