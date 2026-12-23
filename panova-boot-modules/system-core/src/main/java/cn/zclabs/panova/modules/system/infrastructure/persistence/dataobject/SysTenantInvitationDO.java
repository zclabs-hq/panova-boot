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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;

/**
 * 租户邀请数据对象，映射 sys_tenant_invitation 表
 * <p>
 * 为支持被邀请人跨租户查询收到的邀请，本表通过 {@code @TenantIgnoreTable} 跳过自动租户条件
 * 管理侧列表按已校验的租户 ID 查询，被邀请人列表按用户 ID 查询，应用服务负责检查邀请操作权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_tenant_invitation")
public class SysTenantInvitationDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 5809157210478346275L;

    /**
     * 被邀请人用户 ID，关联 {@code sys_user.id}
     */
    private Long inviteeUserId;

    /**
     * 被邀请人脱敏标识（账号、手机号或邮箱脱敏文本），邀请发出时落盘
     */
    private String inviteeIdentifier;

    /**
     * 发出邀请的用户 ID，关联 {@code sys_user.id}
     */
    private Long inviterUserId;

    /**
     * 邀请状态，取值见 {@link cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus}
     */
    private Integer status;

    /**
     * 邀请过期时间，过期后不能再接受
     */
    private Instant expireAt;

    /**
     * 处理时间：接受、拒绝、撤销或标记过期时写入
     */
    private Instant handledAt;

    /**
     * 发出邀请的租户 ID，关联 {@code sys_tenant.id}
     */
    private Long tenantId;
}
