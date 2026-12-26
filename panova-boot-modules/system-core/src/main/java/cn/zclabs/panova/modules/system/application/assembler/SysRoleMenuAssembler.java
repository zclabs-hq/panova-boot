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

package cn.zclabs.panova.modules.system.application.assembler;

import cn.zclabs.panova.infrastructure.scaffold.Assembler;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditAndVersionFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreTenantField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleMenu;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysRoleMenuDO;
import org.mapstruct.Mapper;

/**
 * 角色菜单关联对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysRoleMenuAssembler extends Assembler<SysRoleMenu, SysRoleMenuVO, SysRoleMenuDO> {

    /**
     * 平台开通菜单后补授租户管理员
     *
     * @param roleId 角色 ID
     * @param menuId 菜单 ID
     * @return {@link SysRoleMenu} 角色菜单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    default SysRoleMenu tenantAdminGrant(Long roleId, Long menuId) {
        return SysRoleMenu.of(roleId, menuId);
    }

    /**
     * 数据对象 → 视图对象
     *
     * @param dataObject 数据对象
     * @return {@link SysRoleMenuVO} 视图对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    SysRoleMenuVO toVO(SysRoleMenuDO dataObject);

    /**
     * 领域实体 → 数据对象
     *
     * @param entity 领域实体
     * @return {@link SysRoleMenuDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @Override
    @IgnoreAuditAndVersionFields
    @IgnoreDeletedField
    @IgnoreTenantField
    SysRoleMenuDO toDO(SysRoleMenu entity);
}
