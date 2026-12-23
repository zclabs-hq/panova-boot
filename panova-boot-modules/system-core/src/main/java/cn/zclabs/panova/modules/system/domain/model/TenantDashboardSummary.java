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

package cn.zclabs.panova.modules.system.domain.model;

/**
 * 平台工作台租户状态汇总读模型
 *
 * @param totalTenants             租户总数
 * @param activeTenants            正常启用且未过宽限期的租户数
 * @param expiringSoonTenants      7 天内临期租户数
 * @param disabledOrExpiredTenants 已停用或已过宽限期的租户数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record TenantDashboardSummary(long totalTenants, long activeTenants,
                                     long expiringSoonTenants, long disabledOrExpiredTenants) {

    /**
     * 库中还没有租户时返回的全零汇总
     *
     * @return {@link TenantDashboardSummary} 全零汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static TenantDashboardSummary empty() {
        return new TenantDashboardSummary(0L, 0L, 0L, 0L);
    }
}
