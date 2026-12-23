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
import cn.zclabs.panova.modules.system.application.dto.position.SysPositionQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.position.SysPositionVO;
import cn.zclabs.panova.modules.system.domain.entity.SysPosition;

import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * 岗位仓储接口，定义岗位的持久化操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public interface SysPositionRepository extends Repository<SysPosition, SysPositionVO, SysPositionQueryDTO, Long> {

    /**
     * 查询全部岗位列表
     *
     * @return {@link List} 岗位返回对象列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysPositionVO> findAll();

    /**
     * 判断岗位集合是否已被用户引用（存在用户-岗位关联），供删除岗位时的前置校验
     *
     * @param positionIds 岗位 ID 集合
     * @return {@code boolean} true 表示存在用户引用，禁止删除
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    boolean existsUserReferenceByPositionIds(Collection<Long> positionIds);

    /**
     * 读取部门岗位绑定需要的唯一岗位映射，重复主键视为数据异常
     *
     * @param ids 岗位 ID 集合
     * @return {@link Map} 唯一岗位映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, SysPositionVO> findUniqueVOMapByIds(Collection<Long> ids);

    /**
     * 在指定工作区内筛出启用的岗位 ID；平台工作区不会自动加租户条件，因此按租户 ID 显式过滤
     *
     * @param tenantId 租户 ID，平台为 {@code null}
     * @param ids      待筛选的岗位 ID
     * @return {@link List} 属于该工作区且启用的岗位 ID；入参为空时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<Long> findEnabledIdsByWorkspace(Long tenantId, Collection<Long> ids);

    /**
     * 统计当前租户内 ID 命中的岗位数量，不区分启用状态；供用户岗位绑定校验存在性
     *
     * @param ids 岗位 ID 集合
     * @return {@code int} 命中的岗位数；空入参时返回 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int countByIds(Collection<Long> ids);

    /**
     * 按岗位主键升序去重递增版本号与更新审计字段，用于关系变更或级联清理
     *
     * @param positionIds 岗位 ID 集合
     * @param tenantId    工作区租户 ID，平台工作区传 {@code null}
     * @return {@code boolean} 所有目标行均更新成功时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersions(Collection<Long> positionIds, Long tenantId);

    /**
     * 按岗位主键、工作区和预期版本号原子递增版本号与更新审计字段
     *
     * @param positionId      岗位 ID
     * @param tenantId        工作区租户 ID，平台工作区传 {@code null}
     * @param expectedVersion 预期乐观锁版本
     * @return {@code boolean} 恰好更新 1 行时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    boolean incrementVersion(Long positionId, Long tenantId, Integer expectedVersion);

    /**
     * 返回当前工作区内 ID 命中的岗位名称，不区分启用状态，供审批记录这类历史内容显示
     *
     * @param tenantId 工作区的租户 ID，平台工作区为空
     * @param ids      岗位 ID 集合
     * @return {@link Map} 岗位 ID 到名称的映射；不存在的岗位不在结果中
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    Map<Long, String> findNameMapByIds(Long tenantId, Collection<Long> ids);
}
