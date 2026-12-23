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

import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysTenantInvitationDO;
import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;

import java.time.Instant;

/**
 * 租户邀请 MyBatis Mapper 接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Mapper
public interface SysTenantInvitationMapper extends BaseMapper<SysTenantInvitationDO> {

    /**
     * 按应用服务校验后的租户 ID 分页查询发出的邀请，并关联租户名称、被邀请人账号和邀请人姓名
     * 本表跳过自动租户条件，由查询显式指定 {@code tenantId}
     *
     * @param page          分页参数
     * @param query         过滤条件（显示状态、被邀请人账号）
     * @param tenantId      已校验的目标租户 ID
     * @param pendingStatus 待处理状态编码
     * @param expiredStatus 已过期状态编码
     * @param now           本次查询判断到期的时间
     * @return {@link IPage} 邀请分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    IPage<SysTenantInvitationVO> selectTenantInvitationPage(IPage<SysTenantInvitationVO> page,
                                                            @Param("query") SysTenantInvitationQueryDTO query, @Param("tenantId") Long tenantId,
                                                            @Param("pendingStatus") int pendingStatus, @Param("expiredStatus") int expiredStatus, @Param("now") Instant now);

    /**
     * 分页查询被邀请人收到的邀请，并关联租户名称与邀请人姓名
     *
     * @param page          分页参数
     * @param query         显示状态筛选条件
     * @param inviteeUserId 被邀请人用户 ID
     * @param pendingStatus 待处理状态编码
     * @param expiredStatus 已过期状态编码
     * @param now           本次查询判断到期的时间
     * @return {@link IPage} 邀请分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    IPage<SysTenantInvitationVO> selectMyInvitationPage(IPage<SysTenantInvitationVO> page,
                                                        @Param("query") SysTenantInvitationQueryDTO query, @Param("inviteeUserId") Long inviteeUserId,
                                                        @Param("pendingStatus") int pendingStatus, @Param("expiredStatus") int expiredStatus, @Param("now") Instant now);

    /**
     * 统计被邀请人收到的尚未到期的待处理邀请
     *
     * @param inviteeUserId 被邀请人用户 ID
     * @param pendingStatus 待处理状态编码
     * @param now           本次查询判断到期的时间
     * @return {@code long} 待处理邀请总数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    long selectPendingCountByInviteeUserId(@Param("inviteeUserId") Long inviteeUserId,
                                           @Param("pendingStatus") int pendingStatus, @Param("now") Instant now);
}
