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

package cn.zclabs.panova.modules.system.application.dto.role.menu;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 角色菜单绑定的全量保存请求，资源数据范围由独立接口维护
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "角色菜单绑定请求", description = "用于提交角色菜单绑定关系。")
public class SysRoleMenuCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 7725324945959980019L;

    /**
     * 角色ID
     */
    @NotNull(message = "{system.role-menu.validation.role.required}")
    @Schema(title = "角色 ID", description = "用于标识角色的唯一编号。", example = "1")
    private Long roleId;

    /**
     * 菜单ID列表（含目录M/菜单C/按钮F）
     */
    @NotNull(message = "{system.role-menu.validation.menu.required}")
    @Schema(title = "菜单 ID 列表", description = "需要处理的菜单唯一标识列表。", example = "[1, 2, 3]")
    private List<Long> menuIds;

    /**
     * 角色版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "角色版本号", description = "读取角色菜单选中项时返回的角色版本号。", example = "0")
    private Integer version;
}
