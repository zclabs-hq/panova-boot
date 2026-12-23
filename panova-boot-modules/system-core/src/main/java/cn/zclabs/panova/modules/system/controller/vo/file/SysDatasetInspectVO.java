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

import cn.zclabs.panova.modules.system.api.exports.dto.ExportDatasetColumnDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 数据模板文件识别结果，返回表头行号、数据行号、列清单及未识别占位符
 *
 * @param valid               模板是否通过占位符校验
 * @param headerRow           表头行号，从 1 开始
 * @param dataRow             数据占位符所在行号，从 1 开始
 * @param columns             识别出的列清单及公式锁定状态
 * @param unknownPlaceholders 导出器未声明的模板占位符
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "数据模板识别结果")
public record SysDatasetInspectVO(
    @Schema(title = "是否通过校验") boolean valid,
    @Schema(title = "表头行号") Integer headerRow,
    @Schema(title = "数据行号") Integer dataRow,
    @Schema(title = "识别列清单") List<ExportDatasetColumnDTO> columns,
    @Schema(title = "未识别占位符") List<String> unknownPlaceholders
) {
}
