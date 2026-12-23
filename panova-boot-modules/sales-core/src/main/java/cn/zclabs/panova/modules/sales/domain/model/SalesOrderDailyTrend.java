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
import java.time.LocalDate;
import java.util.Objects;

/**
 * 按日统计的销售订单数量与金额读模型（按当前用户数据范围聚合）
 *
 * @param date       按调用方传入时区换算的下单日期
 * @param orderCount 当日可见订单数
 * @param amount     当日可见订单金额汇总，为空时按零处理
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record SalesOrderDailyTrend(LocalDate date, long orderCount, BigDecimal amount) {

    /**
     * 空金额按零处理，避免调用方重复判空
     */
    public SalesOrderDailyTrend {
        amount = Objects.requireNonNullElse(amount, BigDecimal.ZERO);
    }

    /**
     * 当日没有订单时返回的全零趋势点位
     *
     * @param date 统计日期
     * @return {@link SalesOrderDailyTrend} 当日全零趋势点位
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-23
     */
    public static SalesOrderDailyTrend empty(LocalDate date) {
        return new SalesOrderDailyTrend(date, 0L, BigDecimal.ZERO);
    }
}
