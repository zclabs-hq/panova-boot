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

package cn.zclabs.panova.modules.system.controller.vo.coderule;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 编码规则，租户规则的名称、最大长度和业务变量沿用平台规则
 *
 * @param id                  规则主键
 * @param tenantId            所属租户 ID，平台规则为空
 * @param ruleCode            规则编码
 * @param ruleName            规则名称，原文或 i18n 键
 * @param displayName         按当前语言翻译的名称，不是词条时同 ruleName
 * @param maxLength           编号最大长度
 * @param variables           可用变量，内置变量加业务变量
 * @param segments            段列表
 * @param resetCycle          重置周期
 * @param sequenceDimensions  独立计数维度
 * @param dateSource          日期来源
 * @param overflowPolicy      溢出策略
 * @param status              状态，0 停用，1 启用
 * @param previewCode         预览编号，不占号，缺值变量显示 {变量编码}，规则不可用时为空
 * @param incompatible        租户规则是否与平台规则不兼容，即引用了已删除的变量或超出最大长度
 * @param incompatibleMessage 不兼容原因（已翻译），兼容时为空
 * @param platformRuleId      租户规则对应的平台规则主键，平台规则为空
 * @param platformRuleVersion 租户规则对应的平台规则版本号，平台规则为空
 * @param version             乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "编码规则", description = "平台规则或租户规则。")
public record SysCodeRuleVO(
    @Schema(title = "主键") Long id,
    @Schema(title = "所属租户 ID", description = "平台规则为空。") Long tenantId,
    @Schema(title = "规则编码") String ruleCode,
    @Schema(title = "规则名称", description = "原文或 i18n 键。") String ruleName,
    @Schema(title = "显示名称", description = "按当前语言翻译后的规则名称。") String displayName,
    @Schema(title = "编号最大长度") Integer maxLength,
    @Schema(title = "可用变量") List<SysCodeVariableVO> variables,
    @Schema(title = "段列表") List<Segment> segments,
    @Schema(title = "重置周期") String resetCycle,
    @Schema(title = "独立计数维度") List<String> sequenceDimensions,
    @Schema(title = "日期来源") String dateSource,
    @Schema(title = "溢出策略") String overflowPolicy,
    @Schema(title = "状态", description = "0 停用，1 启用。") Integer status,
    @Schema(title = "预览编号", description = "不占号。") String previewCode,
    @Schema(title = "是否不兼容", description = "租户规则引用了平台已删除的变量，或超出最大长度。") boolean incompatible,
    @Schema(title = "不兼容原因", description = "兼容时为空。") String incompatibleMessage,
    @Schema(title = "平台规则主键", description = "租户规则继承的平台规则 ID，平台规则为空。") Long platformRuleId,
    @Schema(title = "平台规则版本号", description = "租户规则继承的平台规则版本，平台规则为空。") Integer platformRuleVersion,
    @Schema(title = "版本号") Integer version) implements Serializable {

    @Serial
    private static final long serialVersionUID = -8105422937013361842L;

    /**
     * 编码规则的一段，只有与 type 相关的字段有值
     *
     * @param type           段种类
     * @param value          TEXT 段的文本
     * @param format         DATE 段的日期格式
     * @param length         SEQUENCE 段的位数
     * @param start          SEQUENCE 段的起始值
     * @param step           SEQUENCE 段的步长
     * @param padding        SEQUENCE 段是否补零
     * @param variable       VARIABLE、MAPPING 段的变量编码
     * @param truncateLength VARIABLE 段的截取长度
     * @param mapping        MAPPING 段的对照表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "SysCodeRuleVO.Segment", title = "编码规则段", description = "规则中的一段，只有与 type 相关的字段有值。")
    public record Segment(
        @Schema(title = "段种类") String type,
        @Schema(title = "文本") String value,
        @Schema(title = "日期格式") String format,
        @Schema(title = "位数") Integer length,
        @Schema(title = "起始值") Long start,
        @Schema(title = "步长") Long step,
        @Schema(title = "是否补零") Boolean padding,
        @Schema(title = "变量编码") String variable,
        @Schema(title = "截取长度") Integer truncateLength,
        @Schema(title = "对照表") Map<String, String> mapping) implements Serializable {

        @Serial
        private static final long serialVersionUID = 3356194178024460295L;

    }
}
