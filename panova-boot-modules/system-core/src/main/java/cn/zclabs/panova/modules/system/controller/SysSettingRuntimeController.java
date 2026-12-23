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

import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.modules.system.application.service.SysSettingRuntimeService;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingCapabilitiesVO;
import cn.zclabs.panova.modules.system.controller.vo.setting.SysSettingLoginPageVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 当前登录上下文的公共运行时设置控制器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "系统运行时设置")
@RequestMapping("/sys/setting-runtime")
public class SysSettingRuntimeController {

    private final SysSettingRuntimeService sysSettingRuntimeService;

    /**
     * 获取登录页配置，无鉴权，供登录页在无登录态时读取版权和登录方式
     *
     * @param loginDevice 登录端类型
     * @return {@link R} 登录页配置结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @GetMapping("/login-page")
    @Operation(summary = "查询登录页配置", description = "登录页在无登录态时读取；返回平台版权、已开启的登录身份类型和是否显示“记住我”，版权文案中的年份占位符由前端替换")
    public R<SysSettingLoginPageVO> getLoginPage(@RequestParam(required = false) String loginDevice) {
        return R.ok(sysSettingRuntimeService.getLoginPage(loginDevice));
    }

    /**
     * 获取当前实例的模块与插件能力清单，无鉴权，登录前和登录后均可读取
     *
     * @return {@link R} 系统能力清单
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @GetMapping("/capabilities")
    @ApiLog(ApiLogMode.FAILURE_ONLY)
    @Operation(summary = "查询系统能力清单", description = "登录前和登录后均可读取；返回已装配的可选业务模块与已启用技术插件标识，不含敏感配置")
    public R<SysSettingCapabilitiesVO> getCapabilities() {
        return R.ok(sysSettingRuntimeService.getCapabilities());
    }
}
