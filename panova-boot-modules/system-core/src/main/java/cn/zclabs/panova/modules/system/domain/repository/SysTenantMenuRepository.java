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

package cn.zclabs.panova.modules.system.domain.repository;

import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.tenant.menu.SysTenantMenuQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantMenu;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 租户菜单开通仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface SysTenantMenuRepository extends Repository<SysTenantMenu, SysTenantMenuVO, SysTenantMenuQueryDTO, Long> {

    /**
     * 查询指定租户已开通的全部菜单关系
     *
     * @param tenantId 租户ID
     * @return {@link List} 开通关系列表（按菜单 ID 升序）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    List<SysTenantMenu> findByTenantId(Long tenantId);

    /**
     * 查询指定租户已开通的菜单 ID 集合
     *
     * @param tenantId 租户ID
     * @return {@link Set} 已开通的菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    Set<Long> findMenuIdsByTenantId(Long tenantId);

    /**
     * 查询指定租户对指定菜单的开通关系
     *
     * @param tenantId 租户ID
     * @param menuId   菜单ID
     * @return {@link SysTenantMenu} 开通关系；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    SysTenantMenu findByTenantIdAndMenuId(Long tenantId, Long menuId);

    /**
     * 批量保存租户菜单开通关系（不再保留已存在记录）
     *
     * @param relations 待保存的开通关系列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    void saveAll(List<SysTenantMenu> relations);

    /**
     * 批量撤销租户对指定菜单的开通关系（逻辑删除）
     *
     * @param tenantId 租户ID
     * @param menuIds  待撤销的菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    void removeByTenantIdAndMenuIds(Long tenantId, Collection<Long> menuIds);
}
