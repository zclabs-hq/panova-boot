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

package cn.zclabs.panova.infrastructure.security.session;

import java.time.Duration;
import java.util.function.Function;

/**
 * 测试中构造 {@link UserContextCache} 的依赖：固定有效期，设置版本按调用时的值返回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public final class UserContextCacheTestSupport {

    private UserContextCacheTestSupport() {
    }

    /**
     * 创建缓存设置提供者
     *
     * @param ttl     缓存有效期
     * @param version 每次读取时返回当前设置版本
     * @return {@link UserContextSettingProvider} 测试用设置提供者
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    public static UserContextSettingProvider settings(Duration ttl, Function<Long, String> version) {
        return new UserContextSettingProvider() {
            @Override
            public Duration userContextCacheTtl() {
                return ttl;
            }

            @Override
            public String settingVersion(Long tenantId) {
                return version.apply(tenantId);
            }
        };
    }
}
