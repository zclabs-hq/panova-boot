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

package cn.zclabs.panova.modules.system.controller.vo.auth;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 通过行为验证码后签发的通行令牌，登录时放在 {@code captchaToken} 中提交
 *
 * @param captchaToken 一次性通行令牌
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Builder
@Schema(title = "验证码通行令牌", description = "通过行为验证码后获得的一次性令牌。")
public record SysCaptchaPassVO(
    @Schema(title = "通行令牌", description = "登录时提交，只能使用一次，且只对验证时填写的账号有效。",
        example = "9b2f6a0c4d1e4f7a8b3c5d6e7f809a1b") String captchaToken) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1842639057712548836L;
}
