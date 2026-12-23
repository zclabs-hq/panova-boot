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
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 发送身份验证码请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@Schema(title = "发送身份验证码请求", description = "选择已验证的邮箱或手机号接收身份验证码。")
public class SysStepUpCodeSendDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -2816950342078151946L;

    /**
     * 接收方式：EMAIL 或 PHONE，必须是已验证的身份
     */
    @NotNull(message = "{auth.validation.step-up-method.required}")
    @Schema(title = "接收方式", description = "EMAIL 或 PHONE，必须是当前用户已验证的身份。", example = "EMAIL")
    private IdentityType identityType;
}
