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

package cn.zclabs.panova.modules.system.application.dto.identity;

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 验证身份请求：账号方式提交当前密码，邮箱或手机号方式提交收到的验证码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Getter
@Setter
@Schema(title = "验证身份请求", description = "绑定、换绑或解绑前，用当前密码或已验证的邮箱、手机号验证身份。")
public class SysIdentityStepUpDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6370914472185390218L;

    /**
     * 验证方式：ACCOUNT 用密码，EMAIL、PHONE 用验证码
     */
    @NotNull(message = "{auth.validation.step-up-method.required}")
    @Schema(title = "验证方式", description = "ACCOUNT 表示用当前密码验证，EMAIL、PHONE 表示向已验证的邮箱或手机号发送验证码。",
        example = "ACCOUNT")
    private IdentityType identityType;

    /**
     * 当前密码摘要，验证方式为 ACCOUNT 时必填
     */
    @Size(max = 128, message = "{auth.validation.step-up-password.invalid}")
    @Schema(title = "当前密码", description = "验证方式为 ACCOUNT 时提交的当前密码摘要。")
    private String password;

    /**
     * 验证码，验证方式为 EMAIL、PHONE 时必填
     */
    @Pattern(regexp = "^\\d{6}$", message = "{auth.validation.verify-code.invalid}")
    @Schema(title = "验证码", description = "验证方式为 EMAIL、PHONE 时提交的 6 位验证码。", example = "382917")
    private String code;
}
