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
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationHistoryQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationRequestQueryDTO;
import cn.zclabs.panova.modules.log.application.service.LogOperationHistoryService;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationHistoryVO;
import cn.zclabs.panova.modules.log.controller.vo.history.LogOperationRequestVO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * 各业务单据共用的操作记录接口：调用方需有单据菜单下“操作日志”按钮的权限，
 * 能否读取某张单据由单据所在模块的 {@code BizAccessProvider} 按数据范围判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@RestController
@RequiredArgsConstructor
@Tag(name = "单据操作记录")
@RequestMapping("/log/operation-history")
@ApiLog(ApiLogMode.NO_BODY)
public class LogOperationHistoryController {

    private final LogOperationHistoryService logOperationHistoryService;

    /**
     * 分页查询单据的操作记录
     *
     * @param query 单据 ID、操作类型、时间范围和分页条件
     * @return {@link R} 操作记录，按记录时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @PostMapping("/page")
    @SaCheckPermission("log:operation-history:view")
    @Operation(summary = "分页查询单据操作记录", description = "返回单据的操作记录和每次修改的字段，单据须在当前用户的数据范围内")
    public R<RPage<LogOperationHistoryVO>> page(@Valid @RequestBody LogOperationHistoryQueryDTO query) {
        return R.ok(logOperationHistoryService.page(query));
    }

    /**
     * 查看触发单据某条操作的接口请求
     *
     * @param query 单据 ID 和操作 ID
     * @return {@link R} 接口请求摘要；操作没有关联接口日志时 data 为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @PostMapping("/request")
    @SaCheckPermission("log:operation-history:view")
    @Operation(summary = "查看单据操作的接口请求", description = "返回触发该操作的接口请求，单据须在当前用户的数据范围内，操作须属于该单据")
    public R<LogOperationRequestVO> request(@Valid @RequestBody LogOperationRequestQueryDTO query) {
        return R.ok(logOperationHistoryService.getOperationRequest(query));
    }
}
