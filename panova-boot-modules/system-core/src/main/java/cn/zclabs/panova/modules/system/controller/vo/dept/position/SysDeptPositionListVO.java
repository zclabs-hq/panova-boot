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

package cn.zclabs.panova.modules.system.controller.vo.dept.position;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 部门岗位关联列表及对应的部门版本号
 *
 * @param items   部门岗位关联列表
 * @param version 部门版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "部门岗位关系与版本", description = "部门岗位关联列表及对应的部门版本号")
public record SysDeptPositionListVO(
    @Schema(title = "部门岗位关联列表", description = "部门当前已绑定的岗位列表")
    List<SysDeptPositionVO> items,
    @Schema(title = "部门版本号", description = "部门当前乐观锁版本号", example = "0")
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4182736459102837461L;
}
