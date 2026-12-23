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

package cn.zclabs.panova.modules.system.support;

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeDateSource;
import cn.zclabs.panova.modules.system.api.enums.CodeOverflowPolicy;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.api.enums.CodeSegmentType;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * 编码规则测试构造器，默认启用的平台规则，最大长度 32，业务变量 billType 和 category
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
public final class SysCodeRuleBuilder {

    /**
     * 已追加的段
     */
    private final List<SysCodeRule.Segment> segments = new ArrayList<>();

    /**
     * 独立计数维度
     */
    private final List<String> sequenceDimensions = new ArrayList<>();

    /**
     * 规则编码
     */
    private String ruleCode = "test.rule";

    /**
     * 编号最大长度
     */
    private Integer maxLength = 32;

    /**
     * 所属租户 ID，平台规则为空
     */
    private Long tenantId;

    /**
     * 重置周期，默认不重置
     */
    private CodeResetCycle resetCycle = CodeResetCycle.NONE;

    /**
     * 日期来源，默认当前日期
     */
    private CodeDateSource dateSource = CodeDateSource.CURRENT_DATE;

    /**
     * 溢出策略，默认扩位
     */
    private CodeOverflowPolicy overflowPolicy = CodeOverflowPolicy.EXPAND;

    /**
     * 状态，默认启用
     */
    private int status = CommonStatus.ENABLED.getCode();

    private SysCodeRuleBuilder() {
    }

    /**
     * 创建构造器
     *
     * @return {@link SysCodeRuleBuilder} 空的构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public static SysCodeRuleBuilder rule() {
        return new SysCodeRuleBuilder();
    }

    /**
     * 追加文本段
     *
     * @param value 输出的文本
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder text(String value) {
        return segment(SysCodeRule.Segment.builder().type(CodeSegmentType.TEXT).value(value).build());
    }

    /**
     * 追加日期段
     *
     * @param format 日期格式
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder date(CodeDateFormat format) {
        return segment(SysCodeRule.Segment.builder().type(CodeSegmentType.DATE).format(format).build());
    }

    /**
     * 追加补零的流水号段，起始值和步长均为 1
     *
     * @param length 位数
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder sequence(int length) {
        return sequence(length, 1, 1, true);
    }

    /**
     * 追加流水号段
     *
     * @param length  位数
     * @param start   起始值
     * @param step    步长
     * @param padding 是否补零
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder sequence(int length, long start, long step, boolean padding) {
        return segment(SysCodeRule.Segment.builder().type(CodeSegmentType.SEQUENCE).length(length).start(start).step(step)
            .padding(padding).build());
    }

    /**
     * 追加变量值段，不截取
     *
     * @param variable 变量编码
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder variable(String variable) {
        return segment(SysCodeRule.Segment.builder().type(CodeSegmentType.VARIABLE).variable(variable).build());
    }

    /**
     * 追加变量值段，只保留前若干个字符
     *
     * @param variable       变量编码
     * @param truncateLength 截取长度
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder variable(String variable, int truncateLength) {
        return segment(SysCodeRule.Segment.builder().type(CodeSegmentType.VARIABLE).variable(variable)
            .truncateLength(truncateLength).build());
    }

    /**
     * 追加映射值段
     *
     * @param variable 变量编码
     * @param mapping  对照表，键为变量取值，值为输出文本
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder mapping(String variable, Map<String, String> mapping) {
        return segment(SysCodeRule.Segment.builder().type(CodeSegmentType.MAPPING).variable(variable).mapping(mapping).build());
    }

    /**
     * 追加任意段
     *
     * @param segment 段
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder segment(SysCodeRule.Segment segment) {
        segments.add(segment);
        return this;
    }

    /**
     * 设置重置周期
     *
     * @param resetCycle 重置周期
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder resetCycle(CodeResetCycle resetCycle) {
        this.resetCycle = resetCycle;
        return this;
    }

    /**
     * 追加独立计数维度
     *
     * @param variables 变量编码
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder sequenceDimensions(String... variables) {
        sequenceDimensions.addAll(Arrays.asList(variables));
        return this;
    }

    /**
     * 设置日期来源
     *
     * @param dateSource 当前日期或业务日期
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder dateSource(CodeDateSource dateSource) {
        this.dateSource = dateSource;
        return this;
    }

    /**
     * 设置溢出策略
     *
     * @param overflowPolicy 溢出策略
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder overflowPolicy(CodeOverflowPolicy overflowPolicy) {
        this.overflowPolicy = overflowPolicy;
        return this;
    }

    /**
     * 设置规则编码
     *
     * @param ruleCode 规则编码
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder ruleCode(String ruleCode) {
        this.ruleCode = ruleCode;
        return this;
    }

    /**
     * 设置编号最大长度
     *
     * @param maxLength 最大长度
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder maxLength(Integer maxLength) {
        this.maxLength = maxLength;
        return this;
    }

    /**
     * 设置所属租户，使规则成为租户规则
     *
     * @param tenantId 租户 ID
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder tenantId(Long tenantId) {
        this.tenantId = tenantId;
        return this;
    }

    /**
     * 设置状态
     *
     * @param status 状态：0 停用，1 启用
     * @return {@link SysCodeRuleBuilder} 当前构造器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRuleBuilder status(int status) {
        this.status = status;
        return this;
    }

    /**
     * 生成规则，不做合法性校验；平台规则带名称和业务变量，租户规则不带
     *
     * @return {@link SysCodeRule} 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    public SysCodeRule build() {
        boolean platform = tenantId == null;
        return SysCodeRule.builder()
            .tenantId(tenantId)
            .ruleCode(ruleCode)
            .ruleName(platform ? "code.rule.sales.order" : null)
            .maxLength(maxLength)
            .variables(platform ? List.of(new SysCodeRule.Variable(CodeVariables.BILL_TYPE, "code.var.bill-type"),
                new SysCodeRule.Variable("category", "code.var.category")) : List.of())
            .segments(List.copyOf(segments))
            .resetCycle(resetCycle)
            .sequenceDimensions(List.copyOf(sequenceDimensions))
            .dateSource(dateSource)
            .overflowPolicy(overflowPolicy)
            .status(status)
            .build();
    }
}
