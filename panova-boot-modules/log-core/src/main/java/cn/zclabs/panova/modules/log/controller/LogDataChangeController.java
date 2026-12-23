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
import cn.zclabs.panova.modules.log.application.dto.datachange.LogDataChangeQueryDTO;
import cn.zclabs.panova.modules.log.application.service.LogDataChangeService;
import cn.zclabs.panova.modules.log.controller.vo.datachange.LogDataChangeVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 数据变更日志查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "数据变更日志")
@RequestMapping("/log/data-change")
@ApiLog(ApiLogMode.NO_BODY)
public class LogDataChangeController {

    private final LogDataChangeService logDataChangeService;

    /**
     * 分页查询数据变更
     *
     * @param query 查询条件
     * @return {@link R} 分页结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @PostMapping("/page")
    @SaCheckPermission("log:data-change:page")
    @Operation(summary = "分页查询数据变更", description = "按表名、主键、变更类型和来源过滤数据变更")
    public R<RPage<LogDataChangeVO>> page(@RequestBody LogDataChangeQueryDTO query) {
        return R.ok(logDataChangeService.page(query));
    }

    /**
     * 数据变更详情
     *
     * @param query 日志主键查询条件
     * @return {@link R} 详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @PostMapping("/detail")
    @SaCheckPermission("log:data-change:detail")
    @Operation(summary = "数据变更详情", description = "按主键查看单条数据变更，字段带列注释")
    public R<LogDataChangeVO> detail(@Valid @RequestBody LogRecordQueryDTO query) {
        return R.ok(logDataChangeService.getDetail(query.getId()));
    }
}
