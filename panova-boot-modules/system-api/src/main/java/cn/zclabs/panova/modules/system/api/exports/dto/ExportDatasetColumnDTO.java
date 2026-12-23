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

/**
 * 数据模板的列定义，决定导出时哪些列可以取消勾选或调整顺序
 *
 * @param key             字段路径或占位符键
 * @param header          列标题
 * @param letter          Excel 列字母，CSV 时按序号生成或为空
 * @param optional        是否允许用户在导出数据时取消勾选
 * @param defaultSelected 是否默认勾选导出
 * @param locked          是否为公式列或公式引用的列，锁定列必须导出且彼此的相对顺序不变
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "数据模板列定义", description = "识别模板后保存的列配置，供用户在导出时勾选和排序")
public record ExportDatasetColumnDTO(
    @Schema(title = "列键名") String key,
    @Schema(title = "表头名称") String header,
    @Schema(title = "列字母") String letter,
    @Schema(title = "可取消") boolean optional,
    @Schema(title = "默认导出") boolean defaultSelected,
    @Schema(title = "是否锁定") boolean locked
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -4829103948572019482L;
}
