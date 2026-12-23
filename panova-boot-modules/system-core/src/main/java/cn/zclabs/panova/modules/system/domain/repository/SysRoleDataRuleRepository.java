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

import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleDataRuleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;

import java.util.Collection;
import java.util.List;

/**
 * 角色数据规则仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface SysRoleDataRuleRepository {

    /**
     * 读取一个角色的全部规则
     *
     * @param roleId 角色
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleDataRule> findByRoleId(Long roleId);

    /**
     * 批量读取多个角色的全部规则，用于授权上限校验
     *
     * @param roleIds 角色 ID 集合
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleDataRule> findByRoleIds(Collection<Long> roleIds);

    /**
     * 读取角色规则的展示数据
     *
     * @param roleId 角色
     * @return {@link List} 规则展示数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleDataRuleVO> findVOByRoleId(Long roleId);

    /**
     * 读取当前用户若干角色在同一资源、同一操作上的规则
     *
     * @param roleIds      角色
     * @param resourceCode 资源编码
     * @param action       READ 或 WRITE
     * @return {@link List} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysRoleDataRule> findByRoleIdsAndResource(Collection<Long> roleIds, String resourceCode, String action);

    /**
     * 批量保存规则
     *
     * @param rules 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void saveAll(List<SysRoleDataRule> rules);

    /**
     * 删除一个角色的全部规则，供全量替换使用
     *
     * @param roleId 角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByRoleId(Long roleId);

    /**
     * 批量删除角色集合的全部数据规则，供角色删除级联清理使用
     *
     * @param roleIds 角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void removeByRoleIds(Collection<Long> roleIds);
}
