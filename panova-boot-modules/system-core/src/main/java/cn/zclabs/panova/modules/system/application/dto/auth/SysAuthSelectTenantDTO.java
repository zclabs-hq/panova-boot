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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 选择租户请求对象（多租户成员首次登录二次确认）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Getter
@Setter
@Schema(title = "选择租户请求", description = "用于多租户用户登录后选择要进入的租户。")
public class SysAuthSelectTenantDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -6453052860393612569L;

    /**
     * 预登录令牌（登录返回的一次性令牌）
     */
    @NotBlank(message = "{auth.validation.pre-auth-ticket.required}")
    @Size(max = 64, message = "{auth.validation.pre-auth-ticket.required}")
    @Schema(title = "预登录令牌", description = "多租户用户登录后选择租户时使用的临时令牌。")
    private String preAuthToken;

    /**
     * 选择进入的租户 ID
     */
    @NotNull(message = "{auth.validation.tenant.required}")
    @Positive(message = "{auth.validation.tenant.required}")
    @Schema(title = "租户 ID", description = "用于标识选择进入的租户的唯一编号。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 登录端类型；与 {@code /sys/auth/login} 保持一致，为空或无法识别时使用 {@code WEB}
     */
    @Schema(title = "登录端类型", description = "登录端类型：WEB / MOBILE_APP / MINI_PROGRAM / PDA_APP，默认 WEB。", example = "WEB")
    private String loginDevice;

    /**
     * 是否记住登录；沿用登录第一步的选择，规则与 {@code /sys/auth/login} 一致
     */
    @Schema(title = "记住我", description = "浏览器端是否记住登录，与登录时的选择保持一致，默认不记住。", example = "false")
    private boolean rememberMe;
}
