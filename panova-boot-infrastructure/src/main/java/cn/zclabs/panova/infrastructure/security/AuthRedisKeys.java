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

package cn.zclabs.panova.infrastructure.security;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 认证相关 Redis 键的命名空间，令牌、会话、登录失败计数、验证码等键都以 {@link #PREFIX} 开头
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthRedisKeys {

    /**
     * 认证键前缀，各组件在其后拼接自己的键类型和标识
     */
    public static final String PREFIX = "panova:auth:";
}
