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
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 岗位角色关联响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Builder
@Schema(title = "岗位角色关联", description = "岗位与角色之间的一条关联记录。")
public class SysPositionRoleVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3719528460917452830L;

    /**
     * 关联ID
     */
    @Schema(title = "关联 ID", description = "当前关联记录的唯一标识。", example = "1925334124419710977")
    private Long id;

    /**
     * 岗位ID
     */
    @Schema(title = "岗位 ID", description = "用于标识岗位的唯一编号。", example = "1925334124419710978")
    private Long positionId;

    /**
     * 角色ID
     */
    @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1925334124419710979")
    private Long roleId;
}
