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

import cn.zclabs.panova.modules.system.controller.vo.position.role.SysPositionRoleVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPositionRole;

import java.util.Collection;
import java.util.List;

/**
 * 岗位角色关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
public interface SysPositionRoleRepository {

    /**
     * 查询岗位的所有角色关联
     *
     * @param positionId 岗位ID
     * @return {@link List} 角色关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysPositionRole> findByPositionId(Long positionId);

    /**
     * 查询岗位的所有角色关联（纯读）
     *
     * @param positionId 岗位ID
     * @return {@link List} 角色关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    List<SysPositionRoleVO> findVOByPositionId(Long positionId);

    /**
     * 批量保存岗位角色关联
     *
     * @param positionRoles 岗位角色关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void saveAll(List<SysPositionRole> positionRoles);

    /**
     * 批量删除岗位集合的所有角色关联，供删除岗位时级联清理
     *
     * @param positionIds 岗位 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByPositionIds(Collection<Long> positionIds);

    /**
     * 查询绑定了指定角色集合的去重岗位 ID，供角色删除级联推进岗位版本
     *
     * @param roleIds 角色 ID 集合
     * @return {@link List} 去重升序岗位 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    List<Long> findPositionIdsByRoleIds(Collection<Long> roleIds);

    /**
     * 批量删除角色集合对应的岗位角色关联，供删除角色时级联清理
     *
     * @param roleIds 角色 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    void removeByRoleIds(Collection<Long> roleIds);

    /**
     * 删除指定岗位下指定角色关联（逻辑删除）
     *
     * @param positionId 岗位ID
     * @param roleIds    角色ID集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    void removeByPositionIdAndRoleIds(Long positionId, Collection<Long> roleIds);

}
