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

package cn.zclabs.panova.modules.sales.controller.vo.order;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import tools.jackson.databind.annotation.JsonSerialize;
import tools.jackson.databind.ser.std.NullSerializer;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.List;

/**
 * 销售订单工作台概览视图（按当前租户及用户数据范围汇总）
 *
 * @param totalCount      可见订单总数
 * @param draftCount      草稿订单数
 * @param pendingCount    待审核订单数
 * @param approvedCount   已审核订单数
 * @param rejectedCount   已拒绝订单数
 * @param monthOrderCount 本月新建订单数
 * @param monthAmount     本月新建订单金额；无金额查看权限时为 {@code null}
 * @param recentTrend     近 7 日下单数量与金额趋势
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
@Schema(title = "销售订单工作台概览", description = "当前数据权限范围内的订单状态分布、本月新建订单金额及近 7 日趋势。")
public record SalesOrderDashboardSummaryVO(
    @Schema(title = "订单总数") long totalCount,
    @Schema(title = "草稿数") long draftCount,
    @Schema(title = "待审核数") long pendingCount,
    @Schema(title = "已审核数") long approvedCount,
    @Schema(title = "已拒绝数") long rejectedCount,
    @Schema(title = "本月新建订单数") long monthOrderCount,
    @Schema(title = "本月新建订单金额") @JsonSerialize(nullsUsing = NullSerializer.class) BigDecimal monthAmount,
    @Schema(title = "近 7 日下单趋势") List<DailyTrend> recentTrend) implements Serializable {

    @Serial
    private static final long serialVersionUID = -2847561920384716254L;

    /**
     * 每日订单数量与金额
     *
     * @param date       日期文本（yyyy-MM-dd）
     * @param orderCount 当日订单数
     * @param amount     当日订单金额；当前用户无权查看金额（{@code HIDDEN}）时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SalesOrderDashboardSummaryVO.DailyTrend", title = "每日销售订单趋势点位", description = "单日订单数量与金额汇总。")
    public record DailyTrend(
        @Schema(title = "日期") String date,
        @Schema(title = "订单数") long orderCount,
        @Schema(title = "订单金额") @JsonSerialize(nullsUsing = NullSerializer.class) BigDecimal amount) implements Serializable {

        @Serial
        private static final long serialVersionUID = 6192837465019283746L;
    }
}
