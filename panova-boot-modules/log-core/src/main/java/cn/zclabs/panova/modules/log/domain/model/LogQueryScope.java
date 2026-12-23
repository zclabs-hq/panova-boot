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

package cn.zclabs.panova.modules.log.domain.model;

/**
 * 日志查询的可见范围，平台可跨租户查询，租户仅可查询自身 TENANT 日志
 *
 * @param platformWorkspace 是否平台作用域
 * @param tenantId          租户作用域下的租户 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogQueryScope(boolean platformWorkspace, Long tenantId) {

    /**
     * 平台作用域，不加租户条件
     *
     * @return {@link LogQueryScope} 平台作用域
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static LogQueryScope platform() {
        return new LogQueryScope(true, null);
    }

    /**
     * 租户查询仅访问当前租户的日志
     *
     * @param tenantId 租户 ID
     * @return {@link LogQueryScope} 租户作用域
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    public static LogQueryScope tenant(Long tenantId) {
        return new LogQueryScope(false, tenantId);
    }
}
