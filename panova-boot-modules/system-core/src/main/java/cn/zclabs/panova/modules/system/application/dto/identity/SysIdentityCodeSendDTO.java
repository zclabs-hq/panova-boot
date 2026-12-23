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

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 发送绑定验证码请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Getter
@Setter
@Schema(title = "发送绑定验证码请求", description = "验证身份后，向待绑定的新邮箱或手机号发送验证码。")
public class SysIdentityCodeSendDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 4185093627751208364L;

    /**
     * 验证身份后签发的令牌
     */
    @NotBlank(message = "{auth.validation.step-up-token.required}")
    @Size(max = 64, message = "{auth.validation.step-up-token.required}")
    @Schema(title = "身份验证令牌", description = "验证身份后签发的令牌，10 分钟内有效。")
    private String stepUpToken;

    /**
     * 待绑定的新邮箱或手机号
     */
    @NotBlank(message = "{system.identity.validation.target.required}")
    @Size(max = 128, message = "{system.identity.validation.target.required}")
    @Schema(title = "新地址", description = "待绑定的新邮箱或手机号，手机号未带国家码时按 +86 处理。", example = "zhangsan@example.com")
    private String target;
}
