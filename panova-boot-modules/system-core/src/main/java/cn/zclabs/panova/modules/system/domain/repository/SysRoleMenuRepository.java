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

import cn.zclabs.panova.modules.system.controller.vo.role.menu.SysRoleMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleMenu;

import java.util.Collection;
import java.util.List;
import java.util.Set;

/**
 * 角色菜单关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface SysRoleMenuRepository {

    /**
     * 查询角色的所有菜单关联
     *
     * @param roleId 角色ID
     * @return {@link List} 菜单关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleMenu> findByRoleId(Long roleId);

    /**
     * 查询角色授权的菜单 ID，保持关联查询顺序
     *
     * @param roleId 角色 ID
     * @return {@link List} 菜单 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<Long> findMenuIdsByRoleId(Long roleId);

    /**
     * 批量查询多个角色授权的菜单 ID 集合（去重），用于授权上限校验
     *
     * @param roleIds 角色 ID 集合
     * @return {@link Set} 菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> findMenuIdsByRoleIds(Collection<Long> roleIds);

    /**
     * 查询角色的所有菜单关联（纯读）
     *
     * @param roleId 角色ID
     * @return {@link List} 菜单关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleMenuVO> findVOByRoleId(Long roleId);

    /**
     * 批量保存角色菜单关联
     *
     * @param roleMenus 角色菜单关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void saveAll(List<SysRoleMenu> roleMenus);

    /**
     * 删除指定角色下指定菜单的关联（逻辑删除）
     *
     * @param roleId  角色ID
     * @param menuIds 菜单ID集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByRoleIdAndMenuIds(Long roleId, java.util.Collection<Long> menuIds);

    /**
     * 删除指定角色集合下指定菜单的关联（逻辑删除）
     *
     * @param roleIds 角色 ID 集合
     * @param menuIds 菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByRoleIdsAndMenuIds(Collection<Long> roleIds, Collection<Long> menuIds);

    /**
     * 查询绑定了指定菜单集合的角色 ID 集合（去重）
     *
     * @param menuIds 菜单 ID 集合
     * @return {@link List} 角色 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<Long> findRoleIdsByMenuIds(Collection<Long> menuIds);

    /**
     * 判断给定角色集合中是否有任意一个仍绑定菜单
     * <p>
     * 供角色批量删除前置校验使用，只判断存在性、不加载关联明细
     *
     * @param roleIds 角色 ID 集合
     * @return {@code boolean} true 表示集合中至少有一个角色仍绑定菜单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    boolean existsByRoleIds(Collection<Long> roleIds);

}
