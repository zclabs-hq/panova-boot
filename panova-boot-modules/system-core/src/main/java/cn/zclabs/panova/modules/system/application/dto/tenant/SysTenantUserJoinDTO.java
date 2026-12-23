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

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 加入租户成员请求对象：平台身份按 {@code tenantId} 指定租户，租户身份忽略该参数、只允许加入当前租户以防越权
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
@Getter
@Setter
@Schema(title = "加入租户成员请求", description = "用于将指定用户加入目标租户。")
public class SysTenantUserJoinDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6762672445280865947L;

    /**
     * 租户ID：以平台身份登录并向指定租户添加用户时必填；以租户身份登录时固定使用当前租户，这个参数不生效
     */
    @Schema(title = "租户 ID", description = "平台工作区需指定租户；租户工作区始终使用当前租户，提交值不会改变查询范围。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 要加入的用户ID
     */
    @NotNull(message = "{system.tenant.validation.user.required}")
    @Schema(title = "用户 ID", description = "用于标识要加入的用户的唯一编号。", example = "1888888888888888888")
    private Long userId;
}
