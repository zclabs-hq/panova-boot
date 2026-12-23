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

import cn.zclabs.panova.modules.system.api.enums.FileFormat;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.Map;

/**
 * 预览或导出单张单据的参数
 *
 * @param templateCode 导出模板编码
 * @param format       格式，须是该模板已维护并启用的格式
 * @param recordId     业务记录 ID，由业务接口按路径填入
 * @param locale       目标文档语言编码，可为空
 * @param brand        本次品牌覆盖，可为空
 * @param customFields 本次自定义字段，可为空
 * @param watermark    PDF 水印参数，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-26
 */
@Builder(toBuilder = true)
@Schema(title = "单条导出", description = "模板编码、格式、语言和本次生成选项。")
public record ExportFileCommandDTO(
    @Schema(title = "模板编码", example = "packing-list") String templateCode,
    @Schema(title = "格式") FileFormat format,
    @Schema(title = "业务记录 ID", description = "由业务接口按路径填入，请求体中的值不生效。") Long recordId,
    @Schema(title = "文档语言", example = "zh-CN") String locale,
    @Schema(title = "品牌覆盖") TemplateBrandDTO brand,
    @Schema(title = "自定义字段") Map<String, Object> customFields,
    @Schema(title = "PDF 水印") WatermarkDTO watermark
) {
}
