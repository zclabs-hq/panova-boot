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

package cn.zclabs.panova.modules.system.application.dto.dept;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 部门分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "部门分页查询请求", description = "用于按条件分页查询部门列表。")
public class SysDeptQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 1648351385703470031L;

    /**
     * 所属组织 ID
     */
    @Schema(title = "所属组织 ID", description = "用于标识所属组织的唯一编号。", example = "1")
    private Long orgId;

    /**
     * 部门名称（模糊匹配）
     */
    @Schema(title = "部门名称", description = "按部门名称筛选，支持模糊匹配。", example = "研发")
    private String name;

    /**
     * 部门编码（模糊匹配）
     */
    @Schema(title = "部门编码", description = "按部门编码筛选，支持模糊匹配。", example = "GENERAL")
    private String code;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
