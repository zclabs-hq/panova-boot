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

package cn.zclabs.panova.modules.system.application.dto.auth;

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 平台代入审计分页查询请求对象：仅平台身份可用，按发起人/目标用户/目标租户/状态筛选代入记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Getter
@Setter
@Schema(title = "平台代入审计分页查询请求", description = "用于按条件分页查询平台代入审计列表。")
public class SysImpersonationQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -5889682122995695997L;

    /**
     * 发起人用户ID（精确匹配）
     */
    @Schema(title = "发起人用户 ID", description = "按发起人用户ID进行精确筛选。", example = "1999999999999999999")
    private Long actorUserId;

    /**
     * 目标用户ID（精确匹配）
     */
    @Schema(title = "目标用户 ID", description = "按目标用户ID进行精确筛选。", example = "1777777777777777777")
    private Long targetUserId;

    /**
     * 目标租户ID（精确匹配）
     */
    @Schema(title = "目标租户 ID", description = "按目标租户ID进行精确筛选。", example = "1888888888888888888")
    private Long targetTenantId;

    /**
     * 代入状态：1-ACTIVE 0-ENDED 2-EXPIRED
     */
    @Schema(title = "代入状态", description = "代入状态：1 表示 ACTIVE，0 表示 ENDED，2 表示 EXPIRED。", example = "1")
    private Integer status;
}
