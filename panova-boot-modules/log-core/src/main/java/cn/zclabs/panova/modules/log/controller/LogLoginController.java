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

package cn.zclabs.panova.modules.log.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.modules.log.application.dto.login.LogLoginQueryDTO;
import cn.zclabs.panova.modules.log.application.service.LogLoginService;
import cn.zclabs.panova.modules.log.controller.vo.login.LogLoginVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 登录日志查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "登录日志")
@RequestMapping("/log/login")
@ApiLog(ApiLogMode.NO_BODY)
public class LogLoginController {

    private final LogLoginService logLoginService;

    /**
     * 分页查询登录日志
     *
     * @param query 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @PostMapping("/page")
    @SaCheckPermission("log:login:page")
    @Operation(summary = "分页查询登录日志", description = "按用户、账号、动作和登录端过滤登录日志")
    public R<RPage<LogLoginVO>> page(@RequestBody LogLoginQueryDTO query) {
        return R.ok(logLoginService.page(query));
    }
}
