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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.entity.HasTenant;
import cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 租户邀请领域实体
 * <p>
 * 邀请发出后标为 {@link TenantInvitationStatus#PENDING}，被邀请人接受后才建立成员关系
 * 待处理以外的状态均为终态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@SuperBuilder
public class SysTenantInvitation extends BaseEntity implements HasTenant {

    @Serial
    private static final long serialVersionUID = -7623318592017488230L;

    /**
     * 发出邀请的租户 ID，关联 {@code sys_tenant.id}
     */
    private Long tenantId;

    /**
     * 被邀请人用户 ID
     */
    private Long inviteeUserId;

    /**
     * 被邀请人脱敏标识（账号、手机号或邮箱脱敏文本），邀请发出时落盘
     */
    private String inviteeIdentifier;

    /**
     * 邀请人用户 ID
     */
    private Long inviterUserId;

    /**
     * 邀请状态，取值见 {@link TenantInvitationStatus}
     */
    private Integer status;

    /**
     * 邀请过期时间
     */
    private Instant expireAt;

    /**
     * 处理时间：接受、拒绝、撤销或标记过期时写入
     */
    private Instant handledAt;

    /**
     * 判断邀请是否处于待处理状态，有效期由 {@link #isExpired(Instant)} 单独判断
     *
     * @return {@code boolean} true 表示待处理
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public boolean isPending() {
        return TenantInvitationStatus.PENDING.matches(this.status);
    }

    /**
     * 判断邀请是否已到截止时间
     *
     * @param now 当前时间
     * @return {@code boolean} 设置了截止时间且已到该时间时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-07
     */
    public boolean isExpired(Instant now) {
        return this.expireAt != null && !this.expireAt.isAfter(now);
    }
}
