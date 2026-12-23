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

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;

/**
 * 按用户时区筛选数据，开始和结束日期必须同时填写，起止两天都计入
 *
 * @param field 时间字段键，未指定时用模板的默认时间字段
 * @param start 起始日期（含）
 * @param end   结束日期（含）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "导出日期范围", description = "按所选时间字段和本地起止日期筛选数据")
public record ExportTimeRangeDTO(
    @Schema(title = "时间字段键") String field,
    @Schema(title = "开始日期") LocalDate start,
    @Schema(title = "结束日期") LocalDate end
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -3928174650291837465L;
}
