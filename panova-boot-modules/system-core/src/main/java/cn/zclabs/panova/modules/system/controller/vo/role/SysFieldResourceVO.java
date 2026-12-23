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

package cn.zclabs.panova.modules.system.controller.vo.role;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 可配置字段级权限的资源及其受控字段清单
 *
 * @param resourceCode 资源稳定编码
 * @param label        按当前语言翻译后的资源展示名称
 * @param fields       受控字段列表（固定字段与当前租户已启用的受控自定义字段）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Builder
@Schema(description = "字段级权限资源")
public record SysFieldResourceVO(
    @Schema(description = "资源编码", example = "sales.order") String resourceCode,
    @Schema(description = "资源名称", example = "销售订单") String label,
    @Schema(description = "受控字段列表") List<Field> fields) {

    /**
     * 单个受控字段的展示信息
     *
     * @param fieldKey          字段属性键（动态字段带 {@code ext.} 前缀）
     * @param label             按当前语言翻译后的字段名称
     * @param editable          字段本身是否支持编辑；为 {@code false} 时仅可配置只读或隐藏
     * @param custom            是否为租户自定义字段
     * @param definitionId      自定义字段定义 ID，固定字段为 {@code null}
     * @param definitionVersion 自定义字段定义版本号，固定字段为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @Builder
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "SysFieldResourceVO.Field", description = "受控字段信息")
    public record Field(
        @Schema(description = "字段键", example = "amount") String fieldKey,
        @Schema(description = "字段名称", example = "金额") String label,
        @Schema(description = "是否支持编辑") boolean editable,
        @Schema(description = "是否为自定义字段") boolean custom,
        @Schema(description = "自定义字段定义 ID") Long definitionId,
        @Schema(description = "自定义字段定义版本号") Integer definitionVersion) {
    }
}
