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

package cn.zclabs.panova.modules.sales.controller;

import cn.dev33.satoken.annotation.SaCheckPermission;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.infrastructure.web.FileResponseWriter;
import cn.zclabs.panova.modules.sales.infrastructure.exports.SalesOrderExporter;
import cn.zclabs.panova.modules.system.api.exports.SysExportApi;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDataCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportFileCommandDTO;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportTaskCommandDTO;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;

/**
 * 销售订单导出控制器，包括单条预览、批量单据导出和列表数据导出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-27
 */
@RestController
@Tag(name = "销售订单")
@RequestMapping("/sls/order")
@RequiredArgsConstructor
public class SalesOrderExportController {

    private final SysExportApi sysExportApi;

    private final SalesOrderExporter salesOrderExporter;

    /**
     * 用导出模板预览路径中指定的订单，不存档
     *
     * @param id       订单 ID
     * @param request  模板编码、格式和本次生成选项
     * @param response 文件响应
     * @throws IOException 文件读取或写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @PostMapping("/{id}/export/preview")
    @SaCheckPermission("sls:order:export")
    @Operation(summary = "预览订单导出", description = "按导出模板生成这张订单的文件，不存档")
    public void previewExport(@PathVariable Long id, @RequestBody ExportFileCommandDTO request,
                              HttpServletResponse response) throws IOException {
        var command = request.toBuilder().recordId(id).build();
        FileResponseWriter.writeAndClose(response, sysExportApi.preview(salesOrderExporter, command), true);
    }

    /**
     * 提交订单批量导出任务
     *
     * @param request 勾选 ID 或筛选条件、模板编码、语言、格式、输出方式和本次生成选项
     * @return {@link R} 导出任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-27
     */
    @PostMapping("/export")
    @SaCheckPermission("sls:order:export")
    @Operation(summary = "批量导出订单", description = "按所选模板生成单据，可逐张生成后打包，也可合并为一份 PDF")
    public R<Long> exportOrders(@RequestBody ExportTaskCommandDTO request) {
        return R.ok(sysExportApi.submit(salesOrderExporter, request));
    }

    /**
     * 提交销售订单数据导出任务，支持按时间和列表条件筛选、选择导出列和调整列顺序
     *
     * @param request 数据导出命令
     * @return {@link R} 后台任务 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @PostMapping("/export-data")
    @SaCheckPermission("sls:order:export-data")
    @Operation(summary = "导出订单数据", description = "按所选数据模板、时间范围、列表筛选条件和列顺序异步导出表格")
    public R<Long> exportOrderData(@RequestBody ExportDataCommandDTO request) {
        return R.ok(sysExportApi.submitDatasetTask(salesOrderExporter, request));
    }
}
