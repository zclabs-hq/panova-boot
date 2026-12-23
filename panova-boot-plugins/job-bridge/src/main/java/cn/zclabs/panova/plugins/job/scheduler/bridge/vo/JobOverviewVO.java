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

package cn.zclabs.panova.plugins.job.scheduler.bridge.vo;

import lombok.Builder;

/**
 * 任务调度概览统计
 *
 * @param jobInfoCount       任务数量
 * @param jobLogCount        执行记录数量
 * @param jobLogSuccessCount 成功记录数量
 * @param executorCount      执行器数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobOverviewVO(Integer jobInfoCount, Integer jobLogCount, Integer jobLogSuccessCount,
                            Integer executorCount) {
}
