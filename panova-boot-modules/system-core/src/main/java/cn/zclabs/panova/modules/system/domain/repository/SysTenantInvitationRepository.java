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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.persistence.repository.Repository;
import cn.zclabs.panova.modules.system.application.dto.tenant.SysTenantInvitationQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantInvitationVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantInvitation;

/**
 * 租户邀请仓储接口
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
public interface SysTenantInvitationRepository
    extends Repository<SysTenantInvitation, SysTenantInvitationVO, SysTenantInvitationQueryDTO, Long> {

    /**
     * 分页查询指定租户发出的邀请，并关联租户名称、被邀请人账号和邀请人姓名
     *
     * @param queryDTO 过滤条件（状态、被邀请人账号）
     * @param tenantId 要查询的租户 ID，应用服务必须根据当前登录身份校验后传入
     * @return {@link RPage} 邀请分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    RPage<SysTenantInvitationVO> findTenantInvitationPage(SysTenantInvitationQueryDTO queryDTO, Long tenantId);

    /**
     * 分页查询被邀请人收到的邀请，并关联租户名称和邀请人姓名，待处理邀请排在前面
     *
     * @param queryDTO      分页参数
     * @param inviteeUserId 被邀请人用户 ID
     * @return {@link RPage} 邀请分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    RPage<SysTenantInvitationVO> findMyInvitationPage(SysTenantInvitationQueryDTO queryDTO, Long inviteeUserId);

    /**
     * 统计被邀请人收到的尚未到期的待处理邀请
     *
     * @param inviteeUserId 被邀请人用户 ID
     * @return {@code long} 待处理邀请总数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    long countPendingByInviteeUserId(Long inviteeUserId);

    /**
     * 查询指定租户发给指定被邀请人的待处理邀请
     *
     * @param tenantId      租户 ID
     * @param inviteeUserId 被邀请人用户 ID
     * @return {@link SysTenantInvitation} 待处理邀请；不存在返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    SysTenantInvitation findPendingByTenantIdAndInviteeId(Long tenantId, Long inviteeUserId);
}
