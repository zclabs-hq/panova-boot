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

package cn.zclabs.panova.modules.system.application.dto.tenant;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户分页查询请求", description = "用于按条件分页查询租户列表。")
public class SysTenantQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -3868591819979621861L;

    /**
     * 租户名称（模糊匹配）
     */
    @Schema(title = "租户名称", description = "按租户名称筛选，支持模糊匹配。", example = "示例")
    private String name;

    /**
     * 租户编码（模糊匹配）
     */
    @Schema(title = "租户编码", description = "按租户编码筛选，支持模糊匹配。", example = "demo")
    private String code;

    /**
     * 租户状态：0-禁用 1-启用 2-归档
     */
    @Schema(title = "租户状态", description = "租户状态：0 表示禁用，1 表示启用，2 表示归档。", example = "1")
    private Integer status;
}
