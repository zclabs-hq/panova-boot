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

package cn.zclabs.panova.modules.system.application.dto.tenant;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户邀请的分页查询参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@Schema(title = "租户邀请分页查询请求", description = "用于分页查询租户发出的邀请。")
public class SysTenantInvitationQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 2190374850163728459L;

    /**
     * 平台工作区查询时指定租户 ID，租户工作区固定使用当前租户
     */
    @Schema(title = "租户 ID", description = "平台工作区需指定租户；租户工作区始终使用当前租户。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 租户发出邀请列表的状态筛选，为空时查询所有状态
     * 个人列表也使用此条件，两份列表均按显示状态筛选
     * 取值见 {@link cn.zclabs.panova.modules.system.api.enums.TenantInvitationStatus}
     */
    @Schema(title = "邀请状态", description = "按显示状态筛选，待处理邀请到期后显示为已过期。为空时返回全部状态。", example = "0")
    private Integer status;

    /**
     * 被邀请人脱敏展示标识关键字
     */
    @Schema(title = "被邀请人标识", description = "按脱敏展示标识模糊筛选。", example = "zh***an")
    private String inviteeAccount;
}
