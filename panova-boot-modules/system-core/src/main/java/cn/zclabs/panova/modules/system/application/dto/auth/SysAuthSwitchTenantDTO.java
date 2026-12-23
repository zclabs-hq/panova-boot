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

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 切换租户请求对象，在当前登录会话中进入另一个租户
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@Schema(title = "切换租户请求", description = "用于在已登录会话中切换当前租户。")
public class SysAuthSwitchTenantDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 4609484182153124628L;

    /**
     * 目标租户 ID
     */
    @NotNull(message = "{auth.validation.tenant.switch.required}")
    @Schema(title = "目标租户 ID", description = "用于标识目标租户的唯一编号。", example = "1888888888888888888")
    private Long tenantId;
}
