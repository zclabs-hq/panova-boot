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

package cn.zclabs.panova.modules.system.controller.vo.dept;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 停用或启用部门时可以一并处理的下级，即状态与目标状态不同的下级部门
 *
 * @param childDeptCount 状态与目标不同的下级部门数，包含各层级
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Builder
@Schema(title = "部门状态变更影响", description = "停用或启用部门时可以一并处理的下级部门数量，即状态与目标状态不同的下级。")
public record SysDeptStatusImpactVO(
    @Schema(title = "下级部门数", description = "状态与目标不同的下级部门数，包含各层级。", example = "4") int childDeptCount)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 4370241070859030532L;
}
