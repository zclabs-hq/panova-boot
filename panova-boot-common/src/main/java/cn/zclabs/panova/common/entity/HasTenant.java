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

package cn.zclabs.panova.common.entity;

/**
 * 标记接口：表示实现类具有租户字段（tenant_id），由 {@code AuditFieldFillHandler} 自动填充
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface HasTenant {

    /**
     * 获取租户 ID
     *
     * @return {@link Long} 租户 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    Long getTenantId();
}
