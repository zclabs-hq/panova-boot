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

package cn.zclabs.panova.infrastructure.security.token;

/**
 * 发起扫码的用途，写入一次性 state，回调时核对，防止登录用的授权码被拿去绑定，反之亦然
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public enum OAuthPurpose {

    /**
     * 登录页扫码登录
     */
    LOGIN,

    /**
     * 个人中心绑定第三方账号
     */
    BIND
}
