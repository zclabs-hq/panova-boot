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

package cn.zclabs.panova.modules.sales.domain.model;

/**
 * 启动时核对的待审核订单，只读取定位订单和防止覆盖并发修改所需的字段
 *
 * @param id       订单 ID
 * @param tenantId 订单所属租户
 * @param version  读取待审核订单时的版本
 * @author payne.zhuang
 * @since 1.0.0 - 2026-10-31
 */
public record SalesOrderApprovalCandidate(Long id, Long tenantId, Integer version) {
}
