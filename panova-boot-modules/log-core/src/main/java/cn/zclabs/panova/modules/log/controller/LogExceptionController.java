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
import cn.zclabs.panova.modules.log.application.dto.LogRecordQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionGroupQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.application.service.LogExceptionService;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionGroupVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 异常日志查询，仅平台后台
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "异常日志")
@RequestMapping("/log/exception")
@ApiLog(ApiLogMode.NO_BODY)
public class LogExceptionController {

    private final LogExceptionService logExceptionService;

    /**
     * 分页查询异常日志
     *
     * @param query 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @PostMapping("/page")
    @SaCheckPermission("log:exception:page")
    @Operation(summary = "分页查询异常日志", description = "按类型、类名、指纹和模块过滤异常日志，仅平台工作区")
    public R<RPage<LogExceptionVO>> page(@RequestBody LogExceptionQueryDTO query) {
        return R.ok(logExceptionService.page(query));
    }

    /**
     * 按 fingerprint 聚合分页
     *
     * @param query 查询条件
     * @return {@link R} 聚合页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @PostMapping("/group/page")
    @SaCheckPermission("log:exception:page")
    @Operation(summary = "异常聚合分页", description = "按 fingerprint 聚合出现次数和最近出现时间")
    public R<RPage<LogExceptionGroupVO>> pageGroup(@RequestBody LogExceptionGroupQueryDTO query) {
        return R.ok(logExceptionService.pageGroup(query));
    }

    /**
     * 异常日志详情，不含堆栈
     *
     * @param query 日志主键查询条件
     * @return {@link R} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @PostMapping("/detail")
    @SaCheckPermission("log:exception:detail")
    @Operation(summary = "异常日志详情", description = "按主键查看单条异常日志，不含堆栈")
    public R<LogExceptionDetailVO> detail(@Valid @RequestBody LogRecordQueryDTO query) {
        return R.ok(logExceptionService.getDetail(query.getId(), false));
    }

    /**
     * 异常日志堆栈
     *
     * @param query 日志主键查询条件
     * @return {@link R} 含堆栈的详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @PostMapping("/stack")
    @SaCheckPermission("log:exception:stack")
    @Operation(summary = "异常日志堆栈", description = "按主键查看单条异常日志，含堆栈")
    public R<LogExceptionDetailVO> stack(@Valid @RequestBody LogRecordQueryDTO query) {
        return R.ok(logExceptionService.getDetail(query.getId(), true));
    }
}
