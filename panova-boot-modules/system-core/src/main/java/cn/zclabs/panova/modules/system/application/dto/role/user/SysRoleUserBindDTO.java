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

package cn.zclabs.panova.modules.system.application.dto.role.user;

import cn.zclabs.panova.modules.system.domain.enums.RoleUserAssignType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 角色用户分配请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "角色用户分配请求", description = "用于批量调整角色与用户的分配关系。")
public class SysRoleUserBindDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3282942790707573282L;

    /**
     * 分配类型
     */
    @NotNull(message = "{system.role-user.validation.assign-type.required}")
    @Schema(title = "分配类型", description = "角色分配的来源或操作类型。", allowableValues = {"BIND", "UNBIND"}, example = "BIND")
    private RoleUserAssignType type;

    /**
     * 角色ID
     */
    @NotNull(message = "{system.role-user.validation.role.required}")
    @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1")
    private Long roleId;

    /**
     * 用户ID列表
     */
    @NotNull(message = "{system.role-user.validation.users.required}")
    @Schema(title = "用户 ID 列表", description = "需要处理的用户唯一标识列表。", example = "[1,2,3]")
    private List<Long> userIds;

}
