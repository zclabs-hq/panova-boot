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
import cn.zclabs.panova.modules.system.controller.vo.user.position.SysUserPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserPosition;
import cn.zclabs.panova.modules.system.domain.model.SysUserPositionSnapshot;

import java.util.Collection;
import java.util.List;

/**
 * 用户岗位关联仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysUserPositionRepository {

    /**
     * 查询用户的所有岗位关联
     *
     * @param userId 用户ID
     * @return {@link List} 岗位关联列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserPosition> findByUserId(Long userId);

    /**
     * 查询用户的所有岗位关联返回对象
     *
     * @param userId 用户ID
     * @return {@link List} 岗位关联返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserPositionVO> findVOByUserId(Long userId);

    /**
     * 一次关联读取当前用户上下文的岗位摘要；部门缺失时仍返回岗位
     *
     * @param userId 用户 ID
     * @return {@link List} 岗位摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.PositionSummary> findContextSummariesByUserId(Long userId);

    /**
     * 查询用户启用岗位的 ID 和各部门主岗位摘要，停用岗位不计入
     *
     * @param userId 用户 ID
     * @return {@link SysUserPositionSnapshot} 岗位摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    SysUserPositionSnapshot findPositionSnapshot(Long userId);

    /**
     * 批量保存用户岗位关联
     *
     * @param userPositions 用户岗位关联实体列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void saveAll(List<SysUserPosition> userPositions);

    /**
     * 删除用户的所有岗位关联
     *
     * @param userId 用户ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    void removeByUserId(Long userId);

    /**
     * 查询绑定了指定岗位的用户 ID 集合（去重）
     *
     * @param positionIds 岗位 ID 集合
     * @return {@link List} 用户 ID 列表，按 ID 升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findUserIdsByPositionIds(Collection<Long> positionIds);

    /**
     * 查询用户在各部门的主岗位
     *
     * @param tenantId 工作区的租户 ID，平台工作区为空
     * @param userIds  用户 ID 集合
     * @return {@link List} 主岗位关联，按用户 ID、部门 ID 升序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserPosition> findPrimaryByUserIds(Long tenantId, Collection<Long> userIds);

    /**
     * 将指定岗位设置为用户在某部门的主岗位：仅更新发生变化的主岗位标记行
     *
     * @param userId     用户ID
     * @param positionId 目标岗位ID
     * @param deptId     部门ID，主岗位唯一性按 (userId, deptId) 维度
     * @return {@code boolean} 任一行发生变更时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean updatePrimaryPosition(Long userId, Long positionId, Long deptId);

}
