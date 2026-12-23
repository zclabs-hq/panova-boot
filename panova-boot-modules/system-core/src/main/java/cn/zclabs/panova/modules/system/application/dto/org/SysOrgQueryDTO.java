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

package cn.zclabs.panova.modules.system.application.dto.org;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 组织分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "组织分页查询请求", description = "用于按条件分页查询组织列表。")
public class SysOrgQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -3302991152467372537L;

    /**
     * 组织名称（模糊匹配）
     */
    @Schema(title = "组织名称", description = "按组织名称筛选，支持模糊匹配。", example = "总")
    private String name;

    /**
     * 组织编码（模糊匹配）
     */
    @Schema(title = "组织编码", description = "按组织编码筛选，支持模糊匹配。", example = "PANOVA")
    private String code;

    /**
     * 组织类型：1-集团/母公司 2-子公司 3-分公司
     */
    @Schema(title = "组织类型", description = "组织类型：1 表示集团或母公司，2 表示子公司，3 表示分公司。", example = "1")
    private Integer orgType;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
