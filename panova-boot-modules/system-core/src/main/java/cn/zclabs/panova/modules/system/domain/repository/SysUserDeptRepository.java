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
import cn.zclabs.panova.modules.system.controller.vo.user.dept.SysUserDeptVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserDept;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 用户部门关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysUserDeptRepository {

    /**
     * 返回用户所在的启用且未删除部门，带主部门和负责标记，按部门排序
     *
     * @param userId 用户 ID
     * @return {@link List} 启用部门的关联与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> findSnapshotRowsByUserId(Long userId);

    /**
     * 一次关联读取当前用户上下文的部门摘要，跳过已删除或停用的部门
     *
     * @param userId 用户 ID
     * @return {@link List} 部门摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.DeptSummary> findContextSummariesByUserId(Long userId);

    /**
     * 批量保存用户部门关联
     *
     * @param userDepartments 用户部门关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void saveAll(List<SysUserDept> userDepartments);

    /**
     * 删除用户的所有部门关联
     *
     * @param userId 用户ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void removeByUserId(Long userId);

    /**
     * 查询这些部门上的用户 ID，供部门停用或删除后清上下文
     *
     * @param deptIds 部门 ID 集合
     * @return {@link List} 用户 ID，按 ID 升序且不重复；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findUserIdsByDeptIds(Collection<Long> deptIds);

    /**
     * 查询这些用户在指定工作区的主部门归属，含部门名称和是否负责人，只含未删除的部门
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userIds  用户 ID 集合
     * @return {@link List} 主部门归属，每人至多一行；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> findPrimaryRowsByUserIds(Long tenantId, Collection<Long> userIds);

    /**
     * 查询这些用户在指定工作区的部门归属及直属上级，只含未删除的部门
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userIds  用户 ID 集合
     * @return {@link List} 部门归属；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> findLeaderRowsByUserIds(Long tenantId, Collection<Long> userIds);

    /**
     * 查询指定工作区某部门内已设置直属上级的归属
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param deptId   部门 ID
     * @return {@link List} 已设置上级的归属
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserDeptVO> findLeaderLinksByDeptId(Long tenantId, Long deptId);

    /**
     * 查询指定工作区这些部门的负责人，部门已删除或停用时视为没有负责人
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param deptIds  部门 ID
     * @return {@link Map} 部门 ID 到负责人用户 ID（按用户 ID 升序）；没有负责人的部门不出现
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, List<Long>> findPrincipalUserIdsByDeptIds(Long tenantId, Collection<Long> deptIds);

}
