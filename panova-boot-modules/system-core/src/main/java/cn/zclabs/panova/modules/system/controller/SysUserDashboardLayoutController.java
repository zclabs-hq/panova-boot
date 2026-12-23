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
import cn.zclabs.panova.modules.system.application.dto.dashboard.SysUserDashboardLayoutResetDTO;
import cn.zclabs.panova.modules.system.application.dto.dashboard.SysUserDashboardLayoutSaveDTO;
import cn.zclabs.panova.modules.system.application.service.SysUserDashboardLayoutService;
import cn.zclabs.panova.modules.system.controller.vo.dashboard.SysUserDashboardLayoutVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

/**
 * 当前用户个人工作台布局控制器
 * <p>
 * 面向登录用户自助维护当前工作区的卡片排序、显隐与宽度档位，登录即可，不设额外按钮权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@RestController
@Validated
@RequiredArgsConstructor
@Tag(name = "个人工作台布局")
@RequestMapping("/sys/user/me/dashboard-layout")
public class SysUserDashboardLayoutController {

    private final SysUserDashboardLayoutService sysUserDashboardLayoutService;

    /**
     * 读取当前登录用户在当前工作区的工作台卡片布局
     *
     * @return {@link R} 个人工作台布局
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @GetMapping
    @SaCheckLogin
    @Operation(summary = "读取我的工作台布局", description = "读取当前登录用户在当前平台或租户工作区保存的卡片布局。")
    public R<SysUserDashboardLayoutVO> getLayout() {
        return R.ok(sysUserDashboardLayoutService.getCurrentUserLayout());
    }

    /**
     * 保存当前登录用户在当前工作区的工作台卡片布局
     *
     * @param saveDTO 布局保存请求
     * @return {@link R} 保存后的工作台布局
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @PutMapping
    @SaCheckLogin
    @Operation(summary = "保存我的工作台布局", description = "覆盖保存当前用户在当前工作区下的卡片顺序、显隐与 12 栏宽度档位。")
    public R<SysUserDashboardLayoutVO> saveLayout(@Valid @RequestBody SysUserDashboardLayoutSaveDTO saveDTO) {
        return R.ok(sysUserDashboardLayoutService.saveCurrentUserLayout(saveDTO));
    }

    /**
     * 重置当前登录用户在当前工作区的工作台布局，恢复默认布局
     *
     * @param dto 打开页面时读取到的乐观锁版本号
     * @return {@link R} 重置后的布局与新版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @DeleteMapping
    @SaCheckLogin
    @Operation(summary = "重置我的工作台布局", description = "清空当前用户在当前工作区下的自定义卡片布局，恢复默认编排并返回新版本。")
    public R<SysUserDashboardLayoutVO> removeLayout(@Valid @RequestBody SysUserDashboardLayoutResetDTO dto) {
        return R.ok(sysUserDashboardLayoutService.removeCurrentUserLayout(dto.version()));
    }
}
