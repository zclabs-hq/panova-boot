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

package cn.zclabs.panova.infrastructure.security.captcha;

/**
 * 行为验证码的校验结果
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public enum BehaviorCaptchaVerifyResult {

    /**
     * 位置和轨迹都通过校验
     */
    PASSED,

    /**
     * 位置不对、点击顺序不对、轨迹像脚本或参数不完整
     */
    FAILED,

    /**
     * 验证码不存在：已过期、已经提交过一次或 ID 无效
     */
    EXPIRED
}
