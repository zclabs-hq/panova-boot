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

package cn.zclabs.panova.modules.system.controller.vo.monitor;

import lombok.Builder;

import java.util.List;

/**
 * 单个实例的监控历史趋势结果
 *
 * @param instanceId 实例标识
 * @param range      查询时间范围，取值为 {@code 1h}、{@code 6h} 或 {@code 24h}
 * @param points     按采样时间升序排列的趋势点列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
public record SysMonitorTrendVO(String instanceId, String range, List<Point> points) {

    /**
     * 单个趋势采样点视图
     *
     * @param capturedAt          采样时刻的 UTC 毫秒时间戳
     * @param systemCpuPercent    系统 CPU 使用率百分比，0 到 100
     * @param processCpuPercent   当前进程 CPU 使用率百分比，0 到 100
     * @param heapUsagePercent    JVM 堆内存使用率百分比，0 到 100
     * @param dbActiveConnections 数据库连接池活跃连接数
     * @param requestDelta        本周期新增 HTTP 请求数
     * @param errorDelta          本周期新增 HTTP 5xx 错误数
     * @param requestRate         本周期每秒请求数（QPS）
     * @param avgTimeMs           本周期请求平均耗时毫秒数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    public record Point(long capturedAt, Double systemCpuPercent, Double processCpuPercent, Double heapUsagePercent,
                        Double dbActiveConnections, Double requestDelta, Double errorDelta, Double requestRate,
                        Double avgTimeMs) {
    }
}
