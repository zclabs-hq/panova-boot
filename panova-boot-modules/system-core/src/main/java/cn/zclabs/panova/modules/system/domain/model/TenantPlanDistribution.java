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
 * 各套餐下租户占比统计读模型
 *
 * @param planId      套餐 ID，未绑定套餐时为空
 * @param planName    套餐名称，未绑定套餐时为空
 * @param tenantCount 归属该套餐的租户数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record TenantPlanDistribution(Long planId, String planName, long tenantCount) {
}
