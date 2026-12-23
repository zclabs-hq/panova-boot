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

import cn.zclabs.panova.modules.system.controller.vo.role.SysRoleFieldRuleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;

import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 角色字段权限规则仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
public interface SysRoleFieldRuleRepository {

    /**
     * 读取指定角色的全部字段权限规则
     *
     * @param roleId 角色 ID
     * @return {@link List} 字段规则列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysRoleFieldRule> findByRoleId(Long roleId);

    /**
     * 读取指定角色已配置字段规则的展示对象
     *
     * @param roleId 角色 ID
     * @return {@link List} 字段规则视图列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysRoleFieldRuleVO> findVOByRoleId(Long roleId);

    /**
     * 读取若干角色的全部字段权限规则，供角色分配防越权批量比对
     *
     * @param roleIds 角色 ID 集合
     * @return {@link List} 字段规则列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysRoleFieldRule> findByRoleIds(Collection<Long> roleIds);

    /**
     * 读取若干角色在指定资源下的字段权限规则
     *
     * @param roleIds      角色 ID 集合
     * @param resourceCode 资源编码
     * @return {@link List} 字段规则列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    List<SysRoleFieldRule> findByRoleIdsAndResource(Collection<Long> roleIds, String resourceCode);

    /**
     * 按资源和字段键批量查询当前租户的角色规则，包含停用字段的历史引用
     *
     * @param keysByResource 各资源下的字段键集合，自定义字段含 {@code ext.} 前缀
     * @return {@link List} 引用这些字段的角色规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    List<SysRoleFieldRule> findByResourceFields(Map<String, Set<String>> keysByResource);

    /**
     * 批量保存角色字段权限规则
     *
     * @param rules 规则列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void saveAll(List<SysRoleFieldRule> rules);

    /**
     * 删除指定角色的全部字段权限规则，供整体覆盖保存使用
     *
     * @param roleId 角色 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    void removeByRoleId(Long roleId);

    /**
     * 按规则主键集合删除可维护范围内的指定规则，保留停用或不可维护字段的原有规则
     *
     * @param ids 待删除规则主键集合
     * @return {@code int} 实际删除的规则数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    int removeByIds(Collection<Long> ids);

    /**
     * 批量删除角色集合的全部字段权限规则，供角色删除级联清理使用
     *
     * @param roleIds 角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void removeByRoleIds(Collection<Long> roleIds);
}
