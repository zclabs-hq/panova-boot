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
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreAuditFields;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.IgnoreDeletedField;
import cn.zclabs.panova.infrastructure.scaffold.mapstruct.MapStructConfiguration;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuOverrideDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantMenu;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantMenuDO;
import org.mapstruct.BeanMapping;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;

/**
 * 租户菜单对象转换器（MapStruct）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Mapper(config = MapStructConfiguration.class)
public interface SysTenantMenuAssembler extends Assembler<SysTenantMenu, SysTenantMenuVO, SysTenantMenuDO> {

    /**
     * 数据对象转响应对象；平台菜单默认值由菜单树查询补充
     *
     * @param dataObject 租户菜单数据对象
     * @return {@link SysTenantMenuVO} 租户菜单响应对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @Mapping(target = "defaultName", ignore = true)
    @Mapping(target = "defaultIcon", ignore = true)
    @Mapping(target = "defaultSort", ignore = true)
    @Mapping(target = "defaultVisible", ignore = true)
    SysTenantMenuVO toVO(SysTenantMenuDO dataObject);

    /**
     * 合并租户菜单关系和平台菜单默认值
     *
     * @param relation 租户菜单关系
     * @param menu     平台菜单
     * @return {@link SysTenantMenuVO} 菜单树使用的租户菜单信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Mapping(target = "id", source = "relation.id")
    @Mapping(target = "version", source = "relation.version")
    @Mapping(target = "tenantId", source = "relation.tenantId")
    @Mapping(target = "menuId", source = "relation.menuId")
    @Mapping(target = "displayName", source = "relation.displayName")
    @Mapping(target = "iconOverride", source = "relation.iconOverride")
    @Mapping(target = "sortOverride", source = "relation.sortOverride")
    @Mapping(target = "visible", source = "relation.visible")
    @Mapping(target = "defaultName", source = "menu.name")
    @Mapping(target = "defaultIcon", source = "menu.icon")
    @Mapping(target = "defaultSort", source = "menu.sort")
    @Mapping(target = "defaultVisible", source = "menu.visible")
    SysTenantMenuVO toTreeRelationVO(SysTenantMenu relation, SysMenuVO menu);

    /**
     * 更新租户菜单的显示覆写字段
     *
     * @param dto      覆写请求
     * @param relation 已开通的租户菜单关系
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @BeanMapping(ignoreByDefault = true)
    @Mapping(target = "displayName", source = "displayName")
    @Mapping(target = "iconOverride", source = "iconOverride")
    @Mapping(target = "sortOverride", source = "sortOverride")
    @Mapping(target = "visible", source = "visible")
    void updateOverride(SysTenantMenuOverrideDTO dto, @MappingTarget SysTenantMenu relation);

    /**
     * 领域实体 → 数据对象；审计和逻辑删除字段由 MyBatis-Plus 自动填充，
     * {@code tenantId} 直接持久化，与 {@code TenantLineScopeHandler} 保持一致
     *
     * @param entity 领域实体
     * @return {@link SysTenantMenuDO} 数据对象
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    @Override
    @IgnoreAuditFields
    @IgnoreDeletedField
    SysTenantMenuDO toDO(SysTenantMenu entity);
}
