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

package cn.zclabs.panova.plugins.job.scheduler.bridge.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.dto.JobChartQueryDTO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobChartVO;
import cn.zclabs.panova.plugins.job.scheduler.bridge.vo.JobOverviewVO;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;

/**
 * 可见范围内的调度概览桥接入口，将前端请求转发至独立调度端
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-19
 */
@Validated
@ResponseBody
@RequiredArgsConstructor
public class JobOverviewBridgeController {

    /**
     * 内网代理客户端
     */
    private final JobBridgeClient jobBridgeClient;

    /**
     * 读取可见范围内的调度概览
     *
     * @return {@link ResponseEntity} 全局任务与执行统计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/overview")
    @SaCheckPermission("job:overview:view")
    @Operation(summary = "查询调度概览", description = "统计当前用户可见范围内的任务和执行情况")
    public ResponseEntity<R<JobOverviewVO>> overview() {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/overview", null, null, JobOverviewVO.class)));
    }

    /**
     * 读取可见范围内的执行趋势
     *
     * @param query 上海时间范围
     * @return {@link ResponseEntity} 指定日期范围的执行趋势
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-19
     */
    @PostMapping("/job/management/overview/chart")
    @SaCheckPermission("job:overview:view")
    @Operation(summary = "查询任务执行趋势", description = "按上海时区的日期范围统计当前用户可见的执行情况")
    public ResponseEntity<R<JobChartVO>> chart(@Valid @RequestBody JobChartQueryDTO query) {
        return JobBridgeControllerSupport.execute(() -> R.ok(
            jobBridgeClient.postForObject("/job/management/overview/chart", query, null, JobChartVO.class)));
    }
}
