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
import cn.zclabs.panova.modules.system.application.dto.menu.SysMenuQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.menu.SysMenuVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMenu;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 菜单仓储接口，定义菜单聚合根的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface SysMenuRepository extends Repository<SysMenu, SysMenuVO, SysMenuQueryDTO, Long> {

    /**
     * 联表查询用户有权限的菜单列表
     *
     * @param userId 用户 ID
     * @return {@link List} 菜单返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuVO> findMenusByUserId(Long userId);

    /**
     * 查询用户在当前工作区可见的菜单 ID，按直接分配和岗位继承的角色授权筛选，并补齐上级目录
     *
     * @param userId 用户 ID
     * @return {@link Set} 菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> findMenuIdsByUserId(Long userId);

    /**
     * 查询全量菜单列表（不分页），按 sort 升序
     *
     * @return {@link List} 全量菜单返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuVO> findAll();

    /**
     * 查询指定父节点下的所有按钮（type = 2），按 sort 升序
     *
     * @param parentId 父节点 ID
     * @return {@link List} 按钮返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuVO> findButtonsByParentId(Long parentId);

    /**
     * 按 sort 升序查询指定可用域的全部菜单，包含已禁用及跨域公共菜单
     * 导航查询使用 {@link #findEnabledByDomain(Integer)}
     *
     * @param domain 域编码：1-平台 / 2-租户
     * @return {@link List} 可用域包含该域的菜单返回对象列表（含已禁用）
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuVO> findAllByDomain(Integer domain);

    /**
     * 查询指定域内允许分配的菜单 ID
     *
     * @param domain 菜单域
     * @return {@link Set} 菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> findAssignableIdsByDomain(Integer domain);

    /**
     * 查询指定域内的非目录菜单 ID，含已禁用菜单
     *
     * @param domain 菜单域
     * @return {@link Set} 菜单 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Set<Long> findNonDirectoryIdsByDomain(Integer domain);

    /**
     * 查询指定域菜单的初始可见性
     *
     * @param domain 菜单域
     * @return {@link Map} 菜单 ID 与可见性映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    Map<Long, Integer> findAssignableVisibilityByDomain(Integer domain);

    /**
     * 按 sort 升序查询指定可用域的启用菜单，包含跨域公共菜单
     *
     * @param domain 域编码：1-平台 / 2-租户
     * @return {@link List} 启用且可用域包含该域的菜单返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysMenuVO> findEnabledByDomain(Integer domain);

}
