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

package cn.zclabs.panova.modules.system.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.modules.system.application.service.SysMonitorService;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorTrendVO;
import cn.zclabs.panova.modules.system.controller.vo.monitor.SysMonitorVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 系统监控控制器，页面打开期间定时轮询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-24
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "系统监控")
@RequestMapping("/sys/monitor")
public class SysMonitorController {

    private final SysMonitorService sysMonitorService;

    /**
     * 一次读取全部在线实例的监控快照，接口日志只记失败，避免轮询写满日志
     *
     * @return {@link R} 监控概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-24
     */
    @GetMapping("/overview")
    @SaCheckPermission("sys:monitor:view")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "查询系统监控概览", description = "返回全部在线实例的健康状态、资源使用和接口统计")
    public R<SysMonitorVO> overview() {
        return R.ok(sysMonitorService.getOverview());
    }

    /**
     * 读取指定实例近 1 小时、6 小时或 24 小时的 Redis 历史趋势，接口日志只记失败
     *
     * @param instanceId 实例标识，为空时默认当前实例
     * @param range      时间窗口，支持 {@code 1h}、{@code 6h}、{@code 24h}
     * @return {@link R} 历史趋势结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @GetMapping("/trends")
    @SaCheckPermission("sys:monitor:view")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "查询监控历史趋势", description = "从 Redis 读取指定实例近 1 小时、6 小时或 24 小时的趋势数据")
    public R<SysMonitorTrendVO> trends(
        @Parameter(description = "实例标识，为空时默认当前实例") @RequestParam(required = false) String instanceId,
        @Parameter(description = "时间窗口：1h、6h 或 24h") @RequestParam(defaultValue = "1h") String range) {
        return R.ok(sysMonitorService.getTrends(instanceId, range));
    }
}
