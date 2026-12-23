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

/**
 * 提供 {@link UserContextCache} 依赖的设置：缓存有效期和设置共享版本，由 system-core 实现
 * 与 {@link UserContextProvider} 分开定义：加载用户要用到依赖 {@link UserContextCache} 的服务，合在一个实现里会形成构造器循环
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface UserContextSettingProvider {

    /**
     * 返回用户上下文缓存的有效期；缓存不区分登录端，使用所有登录端中最长的免登录时长
     *
     * @return {@link Duration} 用户上下文缓存 TTL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    Duration userContextCacheTtl();

    /**
     * 读取目标工作区的设置版本，构建缓存时用它检查设置是否变化
     *
     * @param tenantId 目标租户 ID，平台传 {@code null}
     * @return {@link String} 用于验证构建结果的设置版本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    String settingVersion(Long tenantId);
}
