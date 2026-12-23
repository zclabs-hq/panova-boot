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

package cn.zclabs.panova.infrastructure.security.verifycode;

/**
 * 验证码用途；Redis 键包含用途，不同用途的验证码不能混用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public enum VerifyCodePurpose {

    /**
     * 验证码登录，只发给已验证的身份
     */
    LOGIN,

    /**
     * 绑定或换绑邮箱、手机号，发给待绑定的新地址
     */
    BIND,

    /**
     * 敏感操作前验证身份，发给当前用户已验证的身份
     */
    STEP_UP
}
