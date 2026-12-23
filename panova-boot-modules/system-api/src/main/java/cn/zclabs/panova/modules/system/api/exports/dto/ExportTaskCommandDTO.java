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

package cn.zclabs.panova.modules.system.api.exports.dto;

import cn.zclabs.panova.modules.system.api.enums.ExportOutputMode;
import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;
import java.util.Map;

/**
 * 批量导出单据的参数，勾选 ID 和筛选条件二选一
 *
 * @param templateCode 导出模板编码
 * @param locale       目标文档语言编码，可为空
 * @param formats      可选择多种格式，合并导出时只能选择 PDF
 * @param outputMode   输出方式，逐张打包或合并为一份 PDF
 * @param recordIds    勾选的记录 ID，按勾选顺序
 * @param query        已应用的筛选和排序
 * @param brand        本次品牌覆盖，可为空
 * @param customFields 本次自定义字段，可为空
 * @param watermark    PDF 水印参数，可为空
 * @param password     PDF 打开密码，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Builder(toBuilder = true)
@Schema(title = "批量导出", description = "范围、模板编码、语言、格式、输出方式和本次生成选项。")
public record ExportTaskCommandDTO(
    @Schema(title = "模板编码", example = "packing-list") String templateCode,
    @Schema(title = "文档语言", example = "zh-CN") String locale,
    @Schema(title = "格式") List<FileFormat> formats,
    @Schema(title = "输出方式", description = "EACH 按单据分别生成文件并打包，MERGED_PDF 将单据合并为一份 PDF。") ExportOutputMode outputMode,
    @Schema(title = "勾选的记录 ID", description = "与筛选条件二选一，按勾选顺序。") List<Long> recordIds,
    @Schema(title = "筛选条件", description = "与勾选 ID 二选一，结构同业务列表的查询参数。") Map<String, Object> query,
    @Schema(title = "品牌覆盖") TemplateBrandDTO brand,
    @Schema(title = "自定义字段") Map<String, Object> customFields,
    @Schema(title = "PDF 水印") WatermarkDTO watermark,
    @Schema(title = "PDF 打开密码") String password
) {
}
