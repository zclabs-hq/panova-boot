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

package cn.zclabs.panova.modules.system.controller.vo.dashboard;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 平台后台工作台系统级概览视图
 *
 * @param totalTenants             租户总数
 * @param activeTenants            正常启用且未过宽限期的租户数
 * @param expiringSoonTenants      7 天内临期租户数
 * @param disabledOrExpiredTenants 已停用或已过宽限期的租户数
 * @param activeSessions           当前在线活跃会话总数
 * @param todayLoginCount          今日登录请求总数
 * @param todayLoginFailureCount   今日登录失败与被拒绝总数
 * @param todayApiCount            今日接口请求总数
 * @param todayExceptionCount      今日系统异常数
 * @param tenantGrowthTrend        近 30 天每日新增租户趋势
 * @param planDistributions        各套餐租户分布占比
 * @param recentApiTrend           近 7 天接口与系统异常趋势
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
@Schema(title = "平台工作台概览", description = "平台后台首页展示的租户、会话、登录与接口运行概览。")
public record SysPlatformDashboardVO(
    @Schema(title = "租户总数") long totalTenants,
    @Schema(title = "正常租户数") long activeTenants,
    @Schema(title = "7 天内临期租户数") long expiringSoonTenants,
    @Schema(title = "停用或过期租户数") long disabledOrExpiredTenants,
    @Schema(title = "在线活跃会话数") long activeSessions,
    @Schema(title = "今日登录次数") long todayLoginCount,
    @Schema(title = "今日登录失败次数") long todayLoginFailureCount,
    @Schema(title = "今日接口请求总数") long todayApiCount,
    @Schema(title = "今日系统异常数") long todayExceptionCount,
    @Schema(title = "近 30 天新增租户趋势") List<DailyCount> tenantGrowthTrend,
    @Schema(title = "套餐租户占比") List<PlanDistribution> planDistributions,
    @Schema(title = "近 7 天接口与系统异常趋势") List<ApiTrendPoint> recentApiTrend) implements Serializable {

    @Serial
    private static final long serialVersionUID = 5109283746152938471L;

    /**
     * 单日统计日期和数量
     *
     * @param date  日期文本（yyyy-MM-dd）
     * @param count 当日数量
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysPlatformDashboardVO.DailyCount", title = "按日计数点位", description = "单日统计日期与数量。")
    public record DailyCount(
        @Schema(title = "日期") String date,
        @Schema(title = "数量") long count) implements Serializable {

        @Serial
        private static final long serialVersionUID = -8374651920384756129L;
    }

    /**
     * 套餐租户分布项
     *
     * @param planId      套餐 ID，未分配套餐时为空
     * @param planName    套餐名称
     * @param tenantCount 该套餐下的租户数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysPlatformDashboardVO.PlanDistribution", title = "套餐租户分布项", description = "单个套餐及其下归属租户数量。")
    public record PlanDistribution(
        @Schema(title = "套餐 ID") Long planId,
        @Schema(title = "套餐名称") String planName,
        @Schema(title = "租户数") long tenantCount) implements Serializable {

        @Serial
        private static final long serialVersionUID = 3928475610293847512L;
    }

    /**
     * 每日接口请求数与系统异常数
     *
     * @param date           日期文本（yyyy-MM-dd）
     * @param apiCount       当日接口请求数
     * @param exceptionCount 当日系统异常数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysPlatformDashboardVO.ApiTrendPoint", title = "接口与系统异常趋势点位", description = "单日接口请求量与系统异常量。")
    public record ApiTrendPoint(
        @Schema(title = "日期") String date,
        @Schema(title = "接口请求数") long apiCount,
        @Schema(title = "系统异常数") long exceptionCount) implements Serializable {

        @Serial
        private static final long serialVersionUID = -1928374650918273645L;
    }
}
