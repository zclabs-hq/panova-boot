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
 * 租户成员分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "租户成员分页查询请求", description = "用于按条件分页查询租户成员列表。")
public class SysTenantUserQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 7009154178777433099L;

    /**
     * 租户ID
     */
    @Schema(title = "租户 ID", description = "用于标识租户的唯一编号。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 用户ID
     */
    @Schema(title = "用户 ID", description = "用于标识用户的唯一编号。", example = "1888888888888888888")
    private Long userId;

    /**
     * 成员状态：0-禁用 1-启用
     */
    @Schema(title = "成员状态", description = "成员状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
