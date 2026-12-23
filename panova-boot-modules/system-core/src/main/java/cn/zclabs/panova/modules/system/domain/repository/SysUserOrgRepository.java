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

import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.org.SysUserOrgVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserOrg;

import java.util.Collection;
import java.util.List;

/**
 * 用户组织关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysUserOrgRepository {

    /**
     * 查询用户的所有组织关联
     *
     * @param userId 用户ID
     * @return {@link List} 组织关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserOrg> findByUserId(Long userId);

    /**
     * 查询用户的所有组织关联返回对象
     *
     * @param userId 用户ID
     * @return {@link List} 组织关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserOrgVO> findVOByUserId(Long userId);

    /**
     * 返回用户所在的启用且未删除组织，带主组织标记，按组织排序
     *
     * @param userId 用户 ID
     * @return {@link List} 启用组织的关联与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserOrgVO> findSnapshotRowsByUserId(Long userId);

    /**
     * 一次关联读取当前用户上下文的组织摘要，跳过已删除、停用或缺失的组织
     *
     * @param userId 用户 ID
     * @return {@link List} 组织摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.OrgSummary> findContextSummariesByUserId(Long userId);

    /**
     * 批量保存用户组织关联
     *
     * @param userOrganizations 用户组织关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void saveAll(List<SysUserOrg> userOrganizations);

    /**
     * 删除用户的所有组织关联
     *
     * @param userId 用户ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void removeByUserId(Long userId);

    /**
     * 将指定组织设置为用户的主组织：仅更新发生变化的主组织标记行
     *
     * @param userId 用户ID
     * @param orgId  目标组织ID
     * @return {@code boolean} 任一行发生变更时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean updatePrimaryOrg(Long userId, Long orgId);

    /**
     * 查询这些组织上的用户 ID
     *
     * @param orgIds 组织 ID 集合
     * @return {@link List} 用户 ID，按 ID 升序且不重复；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findUserIdsByOrgIds(Collection<Long> orgIds);

    /**
     * 查询这些用户在指定工作区的主组织
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param userIds  用户 ID
     * @return {@link List} 主组织 ID，已去重；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findPrimaryOrgIdsByUserIds(Long tenantId, Collection<Long> userIds);
}
