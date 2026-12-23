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

import java.util.List;

/**
 * 任务执行趋势统计
 *
 * @param triggerDayList             统计日期
 * @param triggerDayCountRunningList 每日运行数量
 * @param triggerDayCountSucList     每日成功数量
 * @param triggerDayCountFailList    每日失败数量
 * @param triggerCountRunningTotal   运行总数
 * @param triggerCountSucTotal       成功总数
 * @param triggerCountFailTotal      失败总数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
@Builder
public record JobChartVO(List<String> triggerDayList, List<Integer> triggerDayCountRunningList,
                         List<Integer> triggerDayCountSucList, List<Integer> triggerDayCountFailList,
                         Integer triggerCountRunningTotal, Integer triggerCountSucTotal,
                         Integer triggerCountFailTotal) {
}
