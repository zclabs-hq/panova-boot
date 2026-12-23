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

import cn.zclabs.panova.modules.system.api.exports.dto.ExportTimeFieldDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * 某个业务的导出字段，供单据模板与数据模板编辑页插入字段、选择时间维度和查看示例数据
 *
 * @param variables    字段路径与值类型的类名
 * @param labels       字段路径与显示名称
 * @param customFields 声明的自定义字段
 * @param timeFields   业务声明的可选时间过滤字段
 * @param example      预览时使用的示例数据
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Builder
@Schema(title = "导出字段", description = "可用字段、自定义字段、可选时间字段和示例数据。")
public record SysExportFieldsVO(
    @Schema(title = "字段", description = "字段路径与值类型。") Map<String, String> variables,
    @Schema(title = "字段名称", description = "字段路径与显示名称，只列声明了名称的字段。") Map<String, String> labels,
    @Schema(title = "自定义字段") List<String> customFields,
    @Schema(title = "可选时间字段") List<ExportTimeFieldDTO> timeFields,
    @Schema(title = "示例数据") Map<String, Object> example
) {
}
