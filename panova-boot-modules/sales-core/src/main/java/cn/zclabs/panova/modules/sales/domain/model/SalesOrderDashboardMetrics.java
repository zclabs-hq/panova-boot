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

import java.math.BigDecimal;
import java.util.Objects;

/**
 * 销售订单工作台状态与本月金额汇总读模型（按当前用户数据范围聚合）
 *
 * @param totalCount      可见订单总数
 * @param draftCount      草稿订单数
 * @param pendingCount    待审核订单数
 * @param approvedCount   已审核订单数
 * @param rejectedCount   已拒绝订单数
 * @param monthOrderCount 本月可见订单数
 * @param monthAmount     本月可见订单金额汇总，为空时按零处理
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record SalesOrderDashboardMetrics(
    long totalCount,
    long draftCount,
    long pendingCount,
    long approvedCount,
    long rejectedCount,
    long monthOrderCount,
    BigDecimal monthAmount) {

    /**
     * 空金额按零处理，避免调用方重复判空
     */
    public SalesOrderDashboardMetrics {
        monthAmount = Objects.requireNonNullElse(monthAmount, BigDecimal.ZERO);
    }

    /**
     * 没有订单时返回的全零汇总
     *
     * @return {@link SalesOrderDashboardMetrics} 全零汇总
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static SalesOrderDashboardMetrics empty() {
        return new SalesOrderDashboardMetrics(0L, 0L, 0L, 0L, 0L, 0L, BigDecimal.ZERO);
    }
}
