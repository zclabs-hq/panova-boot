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
import cn.zclabs.panova.modules.log.application.dto.operation.LogOperationQueryDTO;
import cn.zclabs.panova.modules.log.application.service.LogOperationService;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 操作日志查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "操作日志")
@RequestMapping("/log/operation")
@ApiLog(ApiLogMode.NO_BODY)
public class LogOperationController {

    private final LogOperationService logOperationService;

    /**
     * 分页查询操作日志
     *
     * @param query 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @PostMapping("/page")
    @SaCheckPermission("log:operation:page")
    @Operation(summary = "分页查询操作日志", description = "按时间范围、模块、动作和业务对象过滤操作日志")
    public R<RPage<LogOperationVO>> page(@RequestBody LogOperationQueryDTO query) {
        return R.ok(logOperationService.page(query));
    }

    /**
     * 操作日志详情
     *
     * @param query 日志主键查询条件
     * @return {@link R} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @PostMapping("/detail")
    @SaCheckPermission("log:operation:detail")
    @Operation(summary = "操作日志详情", description = "按主键查看单条操作日志，含操作类型、附加摘要和上下文")
    public R<LogOperationDetailVO> detail(@Valid @RequestBody LogRecordQueryDTO query) {
        return R.ok(logOperationService.getDetail(query.getId()));
    }
}
