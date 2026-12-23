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

/**
 * 支持导出模板的业务声明，包含本地化名称及可选时间过滤字段
 *
 * @param businessModule   业务模块
 * @param businessType     业务类型
 * @param label            按当前语言翻译的业务显示名称
 * @param supportsDocument 是否支持单据模板导出
 * @param supportsDataset  是否支持数据模板导出
 * @param timeFields       可选时间过滤字段列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "可导出业务")
public record SysExportBusinessVO(
    @Schema(title = "业务模块", example = "sales") String businessModule,
    @Schema(title = "业务类型", example = "order") String businessType,
    @Schema(title = "业务名称") String label,
    @Schema(title = "支持单据模板") boolean supportsDocument,
    @Schema(title = "支持数据模板") boolean supportsDataset,
    @Schema(title = "可选时间字段") List<ExportTimeFieldDTO> timeFields
) {
}
