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

package cn.zclabs.panova.modules.system.controller.vo.tenant;

import cn.zclabs.panova.common.core.BaseVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.time.Instant;

/**
 * 租户邀请响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Schema(title = "租户邀请", description = "租户向已有账号发出的加入邀请及其处理状态。")
public class SysTenantInvitationVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -4036829177501284634L;

    /**
     * 发出邀请的租户 ID
     */
    @Schema(title = "租户 ID", description = "发出邀请的租户。")
    private Long tenantId;

    /**
     * 发出邀请的租户名称
     */
    @Schema(title = "租户名称", description = "发出邀请的租户名称。")
    private String tenantName;

    /**
     * 被邀请人用户 ID，仅个人中心“我的邀请”返回
     */
    @Schema(title = "被邀请人用户 ID", description = "收到邀请的用户，仅个人邀请列表返回。")
    private Long inviteeUserId;

    /**
     * 被邀请人脱敏展示标识，由租户发出的邀请列表返回
     */
    @Schema(title = "被邀请人标识", description = "脱敏后的受邀人展示标识，不暴露真实账号全文。")
    private String inviteeAccount;

    /**
     * 邀请人用户 ID
     */
    @Schema(title = "邀请人用户 ID", description = "发起邀请的用户。")
    private Long inviterUserId;

    /**
     * 发出邀请的用户姓名
     */
    @Schema(title = "邀请人姓名", description = "发起邀请的用户名称。")
    private String inviterName;

    /**
     * 邀请状态，取值见 {@link cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus}
     */
    @Schema(title = "邀请状态", description = "0 待处理、1 已接受、2 已拒绝、3 已撤销、4 已过期。", example = "0")
    private Integer status;

    /**
     * 邀请过期时间
     */
    @Schema(title = "过期时间", description = "超过该时间后邀请不能再被接受。")
    private Instant expireAt;

    /**
     * 接受、拒绝、撤销或标记过期的时间
     */
    @Schema(title = "处理时间", description = "被邀请人或邀请方处理邀请的时间。")
    private Instant handledAt;
}
