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
import cn.zclabs.panova.modules.system.controller.vo.user.org.SysUserOrgVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysUserOrgDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.util.List;

/**
 * 用户组织关联 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Mapper
public interface SysUserOrgMapper extends BaseMapper<SysUserOrgDO> {

    /**
     * 查询用户的所有组织关联（LEFT JOIN sys_org 携带组织名称）
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @return {@link List} 用户组织关联响应对象列表；无关联时返回空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserOrgVO> selectVOListByUserId(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /**
     * 查询用户所在的启用且未删除组织，带主组织标记，停用组织不进入登录摘要
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @return {@link List} 有效组织关联与名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserOrgVO> selectSnapshotRowsByUserId(@Param("tenantId") Long tenantId, @Param("userId") Long userId);

    /**
     * 关联读取组织上下文摘要，跳过已删除、停用或缺失的组织，限定当前工作区
     *
     * @param tenantId 租户 ID；平台工作区为 null，只返回平台归属的组织关联
     * @param userId   用户 ID
     * @return {@link List} 组织摘要
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    List<SysUserContextVO.OrgSummary> selectContextSummariesByUserId(@Param("tenantId") Long tenantId,
                                                                     @Param("userId") Long userId);

    /**
     * 清除用户全部主组织标记（切换主组织第一步）
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @param orgId    目标主组织 ID（排除该行以避免同态重复更新）
     * @return {@code int} 实际影响的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updateClearPrimaryFlag(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                               @Param("orgId") Long orgId);

    /**
     * 将指定组织设为主组织（切换主组织第二步，仅更新原非主组织行）
     *
     * @param tenantId 租户 ID；平台工作区为 null
     * @param userId   用户 ID
     * @param orgId    目标组织 ID
     * @return {@code int} 实际影响的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    int updateSetPrimaryFlag(@Param("tenantId") Long tenantId, @Param("userId") Long userId,
                             @Param("orgId") Long orgId);
}
