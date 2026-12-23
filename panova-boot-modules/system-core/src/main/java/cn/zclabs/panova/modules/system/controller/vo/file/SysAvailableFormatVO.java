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

package cn.zclabs.panova.modules.system.controller.vo.file;

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 可用导出模板里已维护并启用的一种格式
 *
 * @param templateId     模板 ID
 * @param fileFormat     文件格式
 * @param archiveFile    是否将导出的文件保存为单据附件
 * @param source         PDF 的源格式，其他格式为空
 * @param columns        数据模板列配置，单据模板为空集合
 * @param timeField      数据模板默认时间字段键，单据模板为空
 * @param timeFieldLabel 按当前语言翻译的默认时间字段显示名称
 * @param maxSpanDays    数据模板允许的最长时间跨度（天），为空表示不限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder
@Schema(title = "可用格式")
public record SysAvailableFormatVO(
    @Schema(title = "模板 ID") Long templateId,
    @Schema(title = "格式") FileFormat fileFormat,
    @Schema(title = "存档文件") boolean archiveFile,
    @Schema(title = "PDF 源格式") FileFormat source,
    @Schema(title = "数据列配置") List<ExportDatasetColumnDTO> columns,
    @Schema(title = "默认时间字段") String timeField,
    @Schema(title = "默认时间字段名称") String timeFieldLabel,
    @Schema(title = "最大日期跨度天数") Integer maxSpanDays
) {
}
