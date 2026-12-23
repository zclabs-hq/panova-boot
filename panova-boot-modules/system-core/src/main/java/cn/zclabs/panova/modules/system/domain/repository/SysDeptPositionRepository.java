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

import cn.zclabs.panova.modules.system.controller.vo.dept.position.SysDeptPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysDeptPosition;
import com.google.common.collect.ImmutableSetMultimap;

import java.util.Collection;
import java.util.List;

/**
 * 部门岗位关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysDeptPositionRepository {

    /**
     * 按部门 ID 集合查询部门岗位关联（纯读，按 dept_id 升序）
     *
     * @param deptIds 部门 ID 集合；为空时返回空列表
     * @return {@link List} 部门岗位关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysDeptPositionVO> findVOByDeptIds(Collection<Long> deptIds);

    /**
     * 按部门查询关联岗位 ID
     *
     * @param deptIds 部门 ID 集合
     * @return {@link ImmutableSetMultimap} 部门到岗位 ID 的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    ImmutableSetMultimap<Long, Long> findPositionIdsByDeptIds(Collection<Long> deptIds);

    /**
     * 查询部门的岗位关联
     *
     * @param deptId 部门ID
     * @return {@link List} 部门岗位关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysDeptPosition> findByDeptId(Long deptId);

    /**
     * 查询部门的岗位关联（纯读）
     *
     * @param deptId 部门ID
     * @return {@link List} 部门岗位关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysDeptPositionVO> findVOByDeptId(Long deptId);

    /**
     * 批量保存部门岗位关联
     *
     * @param deptPositions 部门岗位关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void saveAll(List<SysDeptPosition> deptPositions);

    /**
     * 批量删除部门集合的所有岗位关联，供删除部门时级联清理
     *
     * @param deptIds 部门 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void removeByDeptIds(Collection<Long> deptIds);

    /**
     * 查询关联指定岗位集合的去重部门 ID，供删除岗位级联推进部门版本
     *
     * @param positionIds 岗位 ID 集合
     * @return {@link List} 去重升序部门 ID 列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    List<Long> findDeptIdsByPositionIds(Collection<Long> positionIds);

    /**
     * 批量删除岗位集合的所有部门关联，供删除岗位时级联清理
     *
     * @param positionIds 岗位 ID 集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void removeByPositionIds(Collection<Long> positionIds);

    /**
     * 删除指定部门下指定岗位关联（逻辑删除）
     *
     * @param deptId      部门ID
     * @param positionIds 岗位ID集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void removeByDeptIdAndPositionIds(Long deptId, Collection<Long> positionIds);
}
