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

package cn.zclabs.panova.modules.system.api.tenant;

/**
 * 其他模块确认租户当前是否可用时使用，不必直接访问 {@code system-core} 仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface SysTenantApi {

    /**
     * 判断租户存在、已启用且未过到期日和宽限期
     *
     * @param tenantId 租户 ID
     * @return {@code boolean} 可用时为 true；租户不存在、停用、归档或到期时为 false
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    boolean isActive(Long tenantId);
}
