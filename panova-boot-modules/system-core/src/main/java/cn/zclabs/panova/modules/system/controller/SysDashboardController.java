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

import cn.dev33.satoken.annotation.SaCheckLogin;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.modules.system.application.service.SysDashboardService;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysPlatformDashboardVO;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysWorkspaceDashboardVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 工作台系统级概览控制器
 * <p>
 * 只提供平台后台与租户工作区的系统概览，业务插件卡片的数据由各业务模块的接口提供
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "工作台概览")
@RequestMapping("/sys/dashboard")
public class SysDashboardController {

    private final SysDashboardService sysDashboardService;

    /**
     * 查询平台后台系统级运行与租户概览
     *
     * @return {@link R} 平台工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @GetMapping("/platform-overview")
    @SaCheckLogin
    @Operation(summary = "查询平台工作台概览", description = "聚合租户概况、在线会话、今日登录与近 7 日接口异常统计，仅允许平台后台会话访问。")
    public R<SysPlatformDashboardVO> getPlatformOverview() {
        return R.ok(sysDashboardService.getPlatformOverview());
    }

    /**
     * 查询租户工作区系统级运行与个人工作概览
     *
     * @return {@link R} 租户工作台概览
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @GetMapping("/workspace-overview")
    @SaCheckLogin
    @Operation(summary = "查询租户工作台概览", description = "聚合租户配额用量、未读站内信与公告、近期后台任务与登录安全记录，仅允许租户工作区会话访问。")
    public R<SysWorkspaceDashboardVO> getWorkspaceOverview() {
        return R.ok(sysDashboardService.getWorkspaceOverview());
    }
}
