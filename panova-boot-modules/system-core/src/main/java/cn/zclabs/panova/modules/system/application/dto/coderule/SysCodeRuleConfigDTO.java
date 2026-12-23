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

package cn.zclabs.panova.modules.system.application.dto.coderule;

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;
import java.util.Map;

/**
 * 规则配置，平台规则和租户规则共用
 *
 * @param segments           段列表，按顺序拼成编号
 * @param resetCycle         重置周期，缺省 NONE
 * @param sequenceDimensions 独立计数维度（变量编码），缺省为空
 * @param dateSource         日期来源，缺省 CURRENT_DATE
 * @param overflowPolicy     流水号超位处理，缺省 EXPAND
 * @param status             状态，0 停用，1 启用，缺省 1
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "编码规则配置", description = "规则的段和规则级配置。")
public record SysCodeRuleConfigDTO(
    @NotNull(message = "{code.rule.validation.segments.required}")
    @Size(max = SysCodeRuleConfigDTO.MAX_SEGMENTS, message = "{code.rule.validation.segments.size}")
    @Schema(title = "段列表", description = "按顺序拼接成编号。") List<Segment> segments,
    @Schema(title = "重置周期", description = "NONE、DAY、WEEK、MONTH、YEAR。", example = "DAY") String resetCycle,
    @Schema(title = "独立计数维度", description = "变量编码列表，每个都要以变量值段或映射值段出现在编号中。") List<String> sequenceDimensions,
    @Schema(title = "日期来源", description = "CURRENT_DATE 或 BUSINESS_DATE。", example = "CURRENT_DATE") String dateSource,
    @Schema(title = "溢出策略", description = "EXPAND 自动扩位，REJECT 拒绝生成。", example = "EXPAND") String overflowPolicy,
    @Schema(title = "状态", description = "0 停用，1 启用。", example = "1") Integer status)
    implements Serializable {

    /**
     * 单条规则最多的段数
     */
    public static final int MAX_SEGMENTS = 50;

    @Serial
    private static final long serialVersionUID = -2087420133190746081L;

    /**
     * 编码规则的一段，各种段共用扁平字段，只填与 type 相关的；同时是数据库段列表 JSON 的元素
     *
     * @param type           段种类
     * @param value          TEXT 段的文本
     * @param format         DATE 段的日期格式，取值见 CodeDateFormat 的格式标识
     * @param length         SEQUENCE 段的位数
     * @param start          SEQUENCE 段的起始值
     * @param step           SEQUENCE 段的步长
     * @param padding        SEQUENCE 段是否补零，缺省补零
     * @param variable       VARIABLE、MAPPING 段的变量编码
     * @param truncateLength VARIABLE 段的截取长度，缺省不截取
     * @param mapping        MAPPING 段的对照表，键为变量取值，值为输出文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(name = "SysCodeRuleConfigDTO.Segment", title = "编码规则段", description = "规则中的一段，只填写与 type 相关的字段。")
    public record Segment(
        @Schema(title = "段种类", description = "TEXT、DATE、SEQUENCE、VARIABLE、MAPPING。", example = "TEXT") String type,
        @Schema(title = "文本", description = "TEXT 段输出的文本。", example = "SO") String value,
        @Schema(title = "日期格式", description = "DATE 段的格式，必须是白名单内的格式。", example = "yyyyMMdd") String format,
        @Schema(title = "位数", description = "SEQUENCE 段的位数。", example = "4") Integer length,
        @Schema(title = "起始值", description = "SEQUENCE 段的起始值。", example = "1") Long start,
        @Schema(title = "步长", description = "SEQUENCE 段的步长。", example = "1") Long step,
        @Schema(title = "是否补零", description = "SEQUENCE 段是否补零，缺省补零。", example = "true") Boolean padding,
        @Schema(title = "变量编码", description = "VARIABLE、MAPPING 段使用的变量编码。", example = "orgCode") String variable,
        @Schema(title = "截取长度", description = "VARIABLE 段只保留前若干个字符，缺省不截取。", example = "2") Integer truncateLength,
        @Schema(title = "对照表", description = "MAPPING 段的对照表，键为变量取值，值为输出文本。") Map<String, String> mapping)
        implements Serializable {

        @Serial
        private static final long serialVersionUID = 6214981174439580162L;

    }
}
