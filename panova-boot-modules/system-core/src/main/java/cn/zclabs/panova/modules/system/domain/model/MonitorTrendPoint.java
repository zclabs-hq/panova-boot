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

import lombok.Builder;

/**
 * 写入 Redis 24 小时历史趋势的精简采样点，仅保留趋势图与告警所需的轻量指标
 *
 * @param capturedAt          采样时刻的 UTC 毫秒时间戳
 * @param systemCpuPercent    系统 CPU 使用率百分比，0 到 100
 * @param processCpuPercent   当前进程 CPU 使用率百分比，0 到 100
 * @param heapUsagePercent    JVM 堆内存使用率百分比，0 到 100
 * @param dbActiveConnections 数据库连接池活跃连接数
 * @param requestDelta        本周期新增 HTTP 请求数，首次采样或重启后为空
 * @param errorDelta          本周期新增 HTTP 5xx 错误数，首次采样或重启后为空
 * @param requestRate         本周期每秒请求数（QPS），首次采样或重启后为空
 * @param avgTimeMs           本周期请求平均耗时毫秒数，无请求或首次采样时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
public record MonitorTrendPoint(long capturedAt, Double systemCpuPercent, Double processCpuPercent,
                                Double heapUsagePercent, Double dbActiveConnections, Double requestDelta,
                                Double errorDelta, Double requestRate, Double avgTimeMs) {
}
