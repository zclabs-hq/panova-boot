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

package cn.zclabs.panova.modules.system.infrastructure.persistence.mapper;

import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.position.SysUserPositionVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserPositionDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户岗位关联 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper
public interface SysUserPositionMapper extends BaseMapper<SysUserPositionDO> {

    /**
     * 查询用户的所有岗位关联（LEFT JOIN sys_position 与 sys_dept 携带岗位、部门名称）
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @return {@link List} 用户岗位关联响应对象列表；无关联时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserPositionVO> selectVOListByUserId(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /**
     * 查询启用且未删除的岗位关联及主岗位标记，供登录时组装岗位摘要
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @return {@link List} 启用岗位的关联与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserPositionVO> selectSnapshotRowsByUserId(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /**
     * 关联读取岗位上下文摘要，跳过已删除或停用的岗位；部门缺失时仍返回岗位，限定当前工作区
     *
     * @param tenantId 租户 ID；平台工作区为 null，只返回平台归属的岗位关联
     * @param userId   用户 ID
     * @return {@link List} 岗位摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.PositionSummary> selectContextSummariesByUserId(@Param("tenantId") Long tenantId,
                                                                          @Param("userId") Long userId);

    /**
     * 清除指定部门下全部主岗位标记（切换主岗第一步）
     *
     * @param tenantId   租户 ID；平台工作区为 null
     * @param userId     用户 ID
     * @param deptId     部门 ID
     * @param positionId 目标主岗位 ID（排除该行以避免同态重复更新）
     * @return {@code int} 实际影响的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updateClearPrimaryFlagInDept(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                                     @Param("deptId") Long deptId, @Param("positionId") Long positionId);

    /**
     * 将指定岗位设为主岗位（切换主岗第二步，仅更新原非主岗位行）
     *
     * @param tenantId   租户 ID；平台工作区为 null
     * @param userId     用户 ID
     * @param positionId 目标岗位 ID
     * @param deptId     部门 ID
     * @return {@code int} 实际影响的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updateSetPrimaryFlag(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                             @Param("positionId") Long positionId, @Param("deptId") Long deptId);
}
