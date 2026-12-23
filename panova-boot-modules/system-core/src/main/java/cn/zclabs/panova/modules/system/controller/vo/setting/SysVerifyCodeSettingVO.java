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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 验证码策略结果
 *
 * @param ttlMinutes          验证码有效期（分钟）
 * @param resendSeconds       同一目标两次发送的最小间隔（秒）
 * @param maxAttempts         输错达到次数后验证码作废
 * @param dailyLimitPerTarget 同一目标每天最多发送次数
 * @param dailyLimitPerIp     同一 IP 每天最多发送次数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Schema(title = "验证码策略结果", description = "接口返回的验证码发送策略。")
public record SysVerifyCodeSettingVO(
    int ttlMinutes,
    int resendSeconds,
    int maxAttempts,
    int dailyLimitPerTarget,
    int dailyLimitPerIp) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5024793118306259741L;

}
