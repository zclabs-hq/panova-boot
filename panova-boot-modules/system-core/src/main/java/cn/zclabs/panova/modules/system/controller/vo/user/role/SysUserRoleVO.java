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

package cn.zclabs.panova.modules.system.controller.vo.user.role;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 用户角色关联响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */

@Getter
@Setter
@Builder
@Schema(title = "用户角色关联", description = "用户与角色之间的一条关联记录。")
public class SysUserRoleVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2938475610293847561L;

    /**
     * 关联ID
     */
    @Schema(title = "关联 ID", description = "当前关联记录的唯一标识。", example = "1925334124419710977")
    private Long id;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1925334124419710978")
    private Long userId;

    /**
     * 角色ID
     */
    @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1925334124419710979")
    private Long roleId;

}
