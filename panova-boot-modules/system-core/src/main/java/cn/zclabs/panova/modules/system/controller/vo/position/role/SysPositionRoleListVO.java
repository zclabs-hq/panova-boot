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

package cn.zclabs.panova.modules.system.controller.vo.position.role;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 岗位角色关联列表及对应的岗位版本号
 *
 * @param items   岗位角色关联列表
 * @param version 岗位版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "岗位角色关系与版本", description = "岗位角色关联列表及对应的岗位版本号")
public record SysPositionRoleListVO(
    @Schema(title = "岗位角色关联列表", description = "岗位当前已绑定的角色列表")
    List<SysPositionRoleVO> items,
    @Schema(title = "岗位版本号", description = "岗位当前乐观锁版本号", example = "0")
    Integer version
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6391847205183947261L;
}
