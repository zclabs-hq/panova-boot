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

import cn.zclabs.panova.common.filter.FilterExpression;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 列表数据导出参数，按指定模板导出符合时间范围和列表筛选条件的记录
 *
 * @param templateId 数据模板 ID，必填
 * @param locale     目标文档语言编码，默认 zh-CN
 * @param timeRange  按用户所在时区填写的日期范围，模板限制跨度时必填
 * @param filter     应用的高级筛选条件组，可为空
 * @param columns    按导出顺序排列的列键，须包含所有必选列并保留锁定列的相对顺序
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder(toBuilder = true)
@Schema(title = "数据导出命令", description = "按选定数据模板、语言、时间范围、列表筛选及列顺序导出表格数据")
public record ExportDataCommandDTO(
    @Schema(title = "数据模板 ID") Long templateId,
    @Schema(title = "文档语言") String locale,
    @Schema(title = "时间范围") ExportTimeRangeDTO timeRange,
    @Schema(title = "列表筛选条件") FilterExpression.Group filter,
    @Schema(title = "导出列键") List<String> columns
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 9182736450192837461L;
}
