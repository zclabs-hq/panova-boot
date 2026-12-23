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

package cn.zclabs.panova.modules.system.application.dto.tenant.plan;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 套餐分页条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@Schema(title = "套餐分页条件", description = "套餐分页查询的名称、编码和启用状态筛选条件")
public class SysTenantPlanQueryDTO extends PageQuery {
    @Serial
    private static final long serialVersionUID = 3280640977654052991L;
    /**
     * 套餐名称
     */
    @Schema(title = "套餐名称", description = "按套餐名称模糊匹配")
    private String name;

    /**
     * 启用状态
     */
    @Schema(title = "启用状态", description = "0 表示停用，1 表示启用；不传时查询全部状态")
    private Integer status;

    /**
     * 套餐编码，精确匹配
     */
    @Schema(title = "套餐编码", description = "按套餐编码精确匹配")
    private String code;
}
