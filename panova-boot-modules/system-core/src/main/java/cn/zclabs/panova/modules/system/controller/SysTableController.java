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
import cn.zclabs.panova.infrastructure.log.capture.ApiLog;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogMode;
import cn.zclabs.panova.modules.system.application.dto.table.SysTableInitQueryDTO;
import cn.zclabs.panova.modules.system.application.service.SysTableInitService;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableInitVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 业务表格统一初始化入口
 * <p>
 * 仅要求登录；已登记业务能力的表格由服务内部按页面注册表校验工作区与分页权限
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Validated
@RestController
@RequiredArgsConstructor
@RequestMapping("/sys/table")
@Tag(name = "表格初始化", description = "统一读取单表列布局、筛选配置、字段权限分组和可见自定义字段。")
public class SysTableController {

    private final SysTableInitService sysTableInitService;

    /**
     * 按稳定表格标识一次性初始化表格配置
     *
     * @param queryDTO 表格标识请求
     * @return {@link R} 统一表格初始化结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @PostMapping("/initialize")
    @SaCheckLogin
    @ApiLog(ApiLogMode.NO_BODY)
    @Operation(summary = "初始化表格", description = "按当前用户和工作区返回布局、筛选、字段权限分组与可见自定义字段。")
    public R<SysTableInitVO> initialize(@Valid @RequestBody SysTableInitQueryDTO queryDTO) {
        return R.ok(sysTableInitService.initialize(queryDTO));
    }
}
