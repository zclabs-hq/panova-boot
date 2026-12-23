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
 * 验证码发送结果
 *
 * @param maskedTarget  掩码后的接收地址
 * @param resendSeconds 多少秒后可以重发
 * @param ttlMinutes    验证码有效分钟数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Builder
@Schema(title = "验证码发送结果", description = "验证码已提交发送，返回重发等待时间和有效期。")
public record SysVerifyCodeSendVO(
    @Schema(title = "接收地址", description = "掩码后的接收地址。", example = "z****@example.com") String maskedTarget,
    @Schema(title = "重发等待秒数", example = "60") int resendSeconds,
    @Schema(title = "有效分钟数", example = "5") int ttlMinutes) implements Serializable {

    @Serial
    private static final long serialVersionUID = -5390186427718305542L;
}
