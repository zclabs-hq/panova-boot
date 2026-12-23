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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.AssociationEntity;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 角色菜单关联领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
public class SysRoleMenu extends AssociationEntity {

    @Serial
    private static final long serialVersionUID = 2350820698874513726L;

    /**
     * 角色ID
     */
    private Long roleId;

    /**
     * 菜单ID（包括目录M/菜单C/按钮F，按钮F的关联即代表拥有该权限标识）
     */
    private Long menuId;

    /**
     * 创建角色菜单关联对象
     *
     * @param roleId 角色ID
     * @param menuId 菜单ID
     * @return {@link SysRoleMenu} 角色菜单关联实体
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static SysRoleMenu of(Long roleId, Long menuId) {
        SysRoleMenu entity = new SysRoleMenu();
        entity.setRoleId(roleId);
        entity.setMenuId(menuId);
        return entity;
    }
}
