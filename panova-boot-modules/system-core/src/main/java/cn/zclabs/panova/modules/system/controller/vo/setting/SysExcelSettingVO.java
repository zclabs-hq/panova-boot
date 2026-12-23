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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 导入导出的数量、分包和并发限制，以及任务面板的显示天数
 *
 * @param maxExportDocuments 单次导出的单据数上限
 * @param zipPartMaxFiles    每个压缩包的文件数上限
 * @param zipPartMaxMb       单个压缩包大小上限，单位 MiB
 * @param mergedPdfMaxPages  合并 PDF 页数上限
 * @param maxConcurrent      每人可同时执行的同类任务数上限
 * @param taskListDays       任务面板默认列出最近多少天的任务
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Schema(title = "导入导出设置")
public record SysExcelSettingVO(
    int maxExportDocuments,
    int zipPartMaxFiles,
    int zipPartMaxMb,
    int mergedPdfMaxPages,
    int maxConcurrent,
    int taskListDays
) {
}
