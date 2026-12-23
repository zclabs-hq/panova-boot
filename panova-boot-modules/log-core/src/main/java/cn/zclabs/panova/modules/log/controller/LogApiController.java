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
import cn.zclabs.panova.modules.log.application.dto.api.LogApiQueryDTO;
import cn.zclabs.panova.modules.log.application.service.LogApiService;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 接口日志查询，仅平台后台
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "接口日志")
@RequestMapping("/log/api")
@ApiLog(ApiLogMode.NO_BODY)
public class LogApiController {

    private final LogApiService logApiService;

    /**
     * 分页查询接口日志
     *
     * @param query 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @PostMapping("/page")
    @SaCheckPermission("log:api:page")
    @Operation(summary = "分页查询接口日志", description = "按方向、方法、路由和状态码过滤接口日志，仅平台工作区")
    public R<RPage<LogApiVO>> page(@RequestBody LogApiQueryDTO query) {
        return R.ok(logApiService.page(query));
    }

    /**
     * 接口日志详情，不含正文
     *
     * @param query 日志主键查询条件
     * @return {@link R} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @PostMapping("/detail")
    @SaCheckPermission("log:api:detail")
    @Operation(summary = "接口日志详情", description = "按主键查看单条接口日志，不含请求和响应正文")
    public R<LogApiDetailVO> detail(@Valid @RequestBody LogRecordQueryDTO query) {
        return R.ok(logApiService.getDetail(query.getId(), false));
    }

    /**
     * 接口日志正文
     *
     * @param query 日志主键查询条件
     * @return {@link R} 含正文的详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @PostMapping("/body")
    @SaCheckPermission("log:api:body")
    @Operation(summary = "接口日志正文", description = "按主键查看单条接口日志，含请求和响应正文")
    public R<LogApiDetailVO> body(@Valid @RequestBody LogRecordQueryDTO query) {
        return R.ok(logApiService.getDetail(query.getId(), true));
    }
}
