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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeDateSource;
import cn.zclabs.panova.modules.system.api.enums.CodeOverflowPolicy;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.api.enums.CodeSegmentType;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.time.LocalDate;
import java.time.temporal.ChronoField;
import java.time.temporal.TemporalField;
import java.util.*;
import java.util.function.Function;

/**
 * 平台或租户的编码规则，tenantId 为空表示平台
 * 租户取号前继承平台规则的名称、长度和变量，日期与变量在一次取号中共用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysCodeRule extends BaseEntity {

    /**
     * 流水位数上限，保证最大值放得进 BIGINT
     */
    public static final int MAX_SEQUENCE_LENGTH = 18;

    /**
     * 编号最大长度上限
     */
    public static final int MAX_CODE_LENGTH = 255;

    /**
     * 流水位数、最大长度、截取长度、起始值和步长的下限
     */
    public static final int MIN_LENGTH = 1;

    /**
     * 内置变量编码
     */
    public static final Set<String> BUILT_IN_VARIABLES = Set.of(
        CodeVariables.ORG_CODE, CodeVariables.DEPT_CODE, CodeVariables.TENANT_CODE);

    @Serial
    private static final long serialVersionUID = 4711870512468809905L;

    /**
     * 缺值变量在预览中的占位格式，参数为变量编码
     */
    private static final String PLACEHOLDER = "{%s}";

    /**
     * 所属租户 ID，平台规则为空
     */
    private Long tenantId;

    /**
     * 规则编码
     */
    private String ruleCode;

    /**
     * 规则名称，原文或 i18n 键，仅平台规则
     */
    private String ruleName;

    /**
     * 编号最大长度，仅平台规则
     */
    private Integer maxLength;

    /**
     * 业务变量声明，仅平台规则
     */
    @Builder.Default
    private List<Variable> variables = List.of();

    /**
     * 段列表，按顺序拼成编号
     */
    @Builder.Default
    private List<Segment> segments = List.of();

    /**
     * 重置周期
     */
    @Builder.Default
    private CodeResetCycle resetCycle = CodeResetCycle.NONE;

    /**
     * 独立计数维度（变量编码），为空时共用一个流水
     */
    @Builder.Default
    private List<String> sequenceDimensions = List.of();

    /**
     * 日期来源
     */
    @Builder.Default
    private CodeDateSource dateSource = CodeDateSource.CURRENT_DATE;

    /**
     * 流水号超出位数时的处理方式
     */
    @Builder.Default
    private CodeOverflowPolicy overflowPolicy = CodeOverflowPolicy.EXPAND;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;

    /**
     * 是否租户规则
     *
     * @return {@code boolean} 租户规则为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean isTenantRule() {
        return tenantId != null;
    }

    /**
     * 从平台规则复制名称、最大长度和业务变量
     *
     * @param platform 同编码的平台规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public void inheritDefinition(SysCodeRule platform) {
        this.ruleName = platform.getRuleName();
        this.maxLength = platform.getMaxLength();
        this.variables = platform.getVariables();
    }

    /**
     * 可引用的变量编码，内置变量加业务变量
     *
     * @return {@link Set} 变量编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Set<String> declaredVariableCodes() {
        Set<String> codes = new HashSet<>(BUILT_IN_VARIABLES);
        variables.stream().filter(Objects::nonNull).map(Variable::code).forEach(codes::add);
        return codes;
    }

    /**
     * 实际用到的变量编码，来自变量值段、映射值段和计数维度
     *
     * @return {@link Set} 变量编码，按首次出现的顺序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Set<String> usedVariables() {
        Set<String> used = new LinkedHashSet<>();
        for (Segment segment : segments) {
            if (segment.isVariableBased()) {
                used.add(segment.variable());
            }
        }
        used.addAll(sequenceDimensions);
        return used;
    }

    /**
     * 取流水号段
     *
     * @return {@link Segment} 第一个流水号段
     * @throws BizException 规则没有流水号段时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Segment sequenceSegment() {
        return segments.stream().filter(segment -> segment.type() == CodeSegmentType.SEQUENCE).findFirst()
            .orElseThrow(() -> BizException.i18n("code.rule.incompatible", ruleCode));
    }

    /**
     * 一个重置周期内最多能发出的编号数量
     *
     * @return {@link Long} 编号数量，没有流水号段或位数、步长不合法时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Long sequenceCapacity() {
        Segment sequence = segments.stream().filter(segment -> segment.type() == CodeSegmentType.SEQUENCE)
            .findFirst().orElse(null);
        if (sequence == null || sequence.length() < MIN_LENGTH
            || sequence.length() > MAX_SEQUENCE_LENGTH || sequence.step() < MIN_LENGTH) {
            return null;
        }
        long max = maxSequenceValue(sequence.length());
        return sequence.start() > max ? 0 : (max - sequence.start()) / sequence.step() + 1;
    }

    /**
     * 指定位数能表示的最大流水值
     *
     * @param length 位数，1 到 {@link #MAX_SEQUENCE_LENGTH}
     * @return {@code long} 全为 9 的数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public static long maxSequenceValue(int length) {
        return Long.parseLong("9".repeat(length));
    }

    /**
     * 写入前校验，遇到第一个问题即抛出
     *
     * @throws BizException 规则不合法时，段级问题带位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public void validate() {
        if (!isTenantRule()) {
            validateDefinition();
        }
        validateConfig();
    }

    /**
     * 校验规则配置，最大长度为空时跳过长度校验
     *
     * @throws BizException 配置不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public void validateConfig() {
        // 1. 检查状态、计数维度和段列表等基础参数
        if (status != null && CommonStatus.isInvalid(status)) {
            throw BizException.i18n("common.status.invalid");
        }
        if (sequenceDimensions.stream().anyMatch(StringUtils::isBlank)) {
            throw BizException.i18n("code.rule.dimension.blank");
        }
        if (segments.isEmpty()) {
            throw BizException.i18n("code.rule.segments.empty");
        }

        // 2. 按位置校验各段，错误提示保留段序号
        Set<String> declared = declaredVariableCodes();
        for (int index = 0; index < segments.size(); index++) {
            validateSegment(declared, segments.get(index), index + 1);
        }

        // 3. 检查各段之间的约束，包括流水号数量、重置周期和总长度
        validateSequenceCount();
        validateDates();
        validateDimensions(declared);
        validateSeparators();
        validateMaxLength();
    }

    /**
     * 计算周期值，取号和预览使用同一个日期
     *
     * @param date 生成编号当天的日期
     * @return {@link String} 周期值，不重置时为空字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String periodValue(LocalDate date) {
        return resetCycle.periodValue(date);
    }

    /**
     * 计算各计数维度在编号上实际输出的值，同时检查变量有值、映射能命中
     *
     * @param values 变量取值，键为变量编码，可为空
     * @return {@link Map} 维度变量编码到输出值，按维度声明顺序，没有维度时为空
     * @throws BizException 变量缺失、映射找不到或规则不可用时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public Map<String, String> dimensionOutputs(Map<String, String> values) {
        // 1. 计算变量段和映射段的实际输出，同一变量只保留首次输出
        sequenceSegment();
        Map<String, String> safeValues = Objects.requireNonNullElse(values, Map.of());
        Map<String, String> outputs = new LinkedHashMap<>();
        for (Segment segment : segments) {
            if (segment.isVariableBased()) {
                outputs.putIfAbsent(segment.variable(),
                    variableOutput(segment, safeValues.get(segment.variable()), false));
            }
        }

        // 2. 按计数维度顺序取出输出值，缺少对应段时拒绝取号
        Map<String, String> dimensions = new LinkedHashMap<>();
        for (String dimension : sequenceDimensions) {
            String output = outputs.get(dimension);
            if (output == null) {
                throw BizException.i18n("code.rule.incompatible", ruleCode);
            }
            dimensions.put(dimension, output);
        }
        return dimensions;
    }

    /**
     * 取号，用流水值拼出完整编号，变量取不到值时报错
     *
     * @param date          生成编号当天的日期
     * @param values        变量取值，键为变量编码，可为空
     * @param sequenceValue 流水值
     * @return {@link String} 完整编号
     * @throws BizException 变量缺失、映射找不到、流水号用尽且策略为拒绝，或超过最大长度时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String render(LocalDate date, Map<String, String> values, long sequenceValue) {
        Map<String, String> safeValues = Objects.requireNonNullElse(values, Map.of());
        return compose(date, sequenceValue,
            segment -> variableOutput(segment, safeValues.get(segment.variable()), false));
    }

    /**
     * 预览，变量取不到值时输出 {@code {变量编码}} 占位，映射找不到仍报错
     *
     * @param date          生成编号当天的日期
     * @param values        变量取值，键为变量编码，可为空
     * @param sequenceValue 流水值
     * @return {@link String} 预览编号
     * @throws BizException 映射找不到、流水号用尽且策略为拒绝，或超过最大长度时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String renderPreview(LocalDate date, Map<String, String> values, long sequenceValue) {
        Map<String, String> safeValues = Objects.requireNonNullElse(values, Map.of());
        return compose(date, sequenceValue,
            segment -> variableOutput(segment, safeValues.get(segment.variable()), true));
    }

    /**
     * 按计数键里存的输出值还原编号，不再截取或映射，取不到值时输出占位
     *
     * @param date          日期段的参考日期
     * @param outputs       变量在编号上实际输出的值，键为变量编码
     * @param sequenceValue 流水值
     * @return {@link String} 编号
     * @throws BizException 流水号用尽且策略为拒绝，或超过最大长度时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public String renderFromOutputs(LocalDate date, Map<String, String> outputs, long sequenceValue) {
        return compose(date, sequenceValue, segment -> {
            String output = outputs.get(segment.variable());
            return StringUtils.isEmpty(output) ? PLACEHOLDER.formatted(segment.variable()) : output;
        });
    }

    /**
     * 按段顺序拼接编号
     *
     * @param date           生成编号当天的日期
     * @param sequenceValue  流水值
     * @param variableOutput 计算变量值段和映射值段输出的函数
     * @return {@link String} 完整编号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private String compose(LocalDate date, long sequenceValue, Function<Segment, String> variableOutput) {
        // 1. 检查流水号位数，拒绝溢出时不继续拼接
        Segment sequence = sequenceSegment();
        String digits = Long.toString(sequenceValue);
        if (digits.length() > sequence.length() && overflowPolicy == CodeOverflowPolicy.REJECT) {
            throw BizException.i18n("code.rule.sequence.exhausted", ruleCode);
        }

        // 2. 按段顺序输出文本、日期、流水号及变量
        StringBuilder builder = new StringBuilder();
        for (Segment segment : segments) {
            switch (segment.type()) {
                case TEXT -> builder.append(segment.value());
                case DATE -> builder.append(segment.format().format(date));
                case SEQUENCE -> builder.append(sequence.padding()
                    ? StringUtils.leftPad(digits, sequence.length(), Chars.ZERO) : digits);
                case VARIABLE, MAPPING -> builder.append(variableOutput.apply(segment));
            }
        }

        // 3. 按字符数检查最终编号长度，包含变量和扩位后的实际内容
        int limit = Objects.requireNonNullElse(maxLength, Integer.MAX_VALUE);
        if (builder.codePointCount(0, builder.length()) > limit) {
            throw BizException.i18n("code.rule.generated.too-long", ruleCode, limit);
        }
        return builder.toString();
    }

    /**
     * 计算变量值段或映射值段的输出，变量值按截取长度截取，映射值查对照表
     *
     * @param segment 变量值段或映射值段
     * @param value   变量取值，可为空
     * @param preview 是否预览，预览时取不到值输出占位，否则报错
     * @return {@link String} 编号上实际输出的值
     * @throws BizException 非预览取不到值，或映射值不在对照表中时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private String variableOutput(Segment segment, String value, boolean preview) {
        if (StringUtils.isEmpty(value)) {
            if (!preview) {
                throw BizException.i18n("code.rule.variable.value-required", ruleCode, segment.variable());
            }
            return PLACEHOLDER.formatted(segment.variable());
        }

        // 映射段必须命中对照表，不按普通变量截取
        if (segment.type() == CodeSegmentType.MAPPING) {
            String output = segment.mapping().get(value);
            if (output == null) {
                throw BizException.i18n("code.rule.mapping.missing", ruleCode, segment.variable(), value);
            }
            return output;
        }

        // 普通变量按 Unicode 码点截取，避免截断 UTF-16 代理对
        Integer truncate = segment.truncateLength();
        if (truncate != null && truncate > 0 && value.codePointCount(0, value.length()) > truncate) {
            return value.substring(0, value.offsetByCodePoints(0, truncate));
        }
        return value;
    }

    /**
     * 校验平台规则的名称、最大长度和业务变量声明
     *
     * @throws BizException 名称为空、最大长度越界或变量声明不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateDefinition() {
        if (StringUtils.isBlank(ruleName)) {
            throw BizException.i18n("code.rule.name.required");
        }
        if (maxLength == null || maxLength < MIN_LENGTH || maxLength > MAX_CODE_LENGTH) {
            throw BizException.i18n("code.rule.max-length.invalid", MAX_CODE_LENGTH);
        }

        Set<String> seen = new HashSet<>();
        for (Variable variable : variables) {
            if (variable == null || StringUtils.isBlank(variable.code())) {
                throw BizException.i18n("code.rule.variable.code.required");
            }
            if (BUILT_IN_VARIABLES.contains(variable.code()) || !seen.add(variable.code())) {
                throw BizException.i18n("code.rule.variable.code.duplicate", variable.code());
            }
            if (StringUtils.isBlank(variable.name())) {
                throw BizException.i18n("code.rule.variable.name.required", variable.code());
            }
        }
    }

    /**
     * 校验单个段的参数
     *
     * @param declared 可引用的变量编码
     * @param segment  段
     * @param position 段的位置，从 1 开始
     * @throws BizException 参数不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateSegment(Set<String> declared, Segment segment, int position) {
        if (segment.type() == null) {
            throw BizException.i18n("code.rule.segment.invalid", position);
        }

        switch (segment.type()) {
            case TEXT -> {
                if (StringUtils.isEmpty(segment.value())) {
                    throw BizException.i18n("code.rule.text.required", position);
                }
            }
            case DATE -> {
                if (segment.format() == null) {
                    throw BizException.i18n("code.rule.date.format.invalid", position);
                }
            }
            case SEQUENCE -> validateSequence(segment, position);
            case VARIABLE -> {
                validateVariableCode(declared, segment.variable(), position);
                if (segment.truncateLength() != null && segment.truncateLength() < MIN_LENGTH) {
                    throw BizException.i18n("code.rule.variable.truncate.invalid", position);
                }
            }
            case MAPPING -> {
                validateVariableCode(declared, segment.variable(), position);
                if (segment.mapping().isEmpty()) {
                    throw BizException.i18n("code.rule.mapping.empty", position);
                }

                if (segment.mapping().entrySet().stream().anyMatch(
                    entry -> StringUtils.isBlank(entry.getKey()) || StringUtils.isEmpty(entry.getValue()))) {
                    throw BizException.i18n("code.rule.mapping.entry.invalid", position);
                }
            }
        }
    }

    /**
     * 校验流水号段的位数、起始值和步长
     *
     * @param sequence 流水号段
     * @param position 段的位置，从 1 开始
     * @throws BizException 位数、起始值或步长不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateSequence(Segment sequence, int position) {
        boolean lengthValid = sequence.length() >= MIN_LENGTH && sequence.length() <= MAX_SEQUENCE_LENGTH;
        if (!lengthValid) {
            throw BizException.i18n("code.rule.sequence.length.invalid", position, MAX_SEQUENCE_LENGTH);
        }
        long max = maxSequenceValue(sequence.length());
        if (sequence.start() < MIN_LENGTH || sequence.start() > max) {
            throw BizException.i18n("code.rule.sequence.start.invalid", position);
        }
        if (sequence.step() < MIN_LENGTH || sequence.step() > max) {
            throw BizException.i18n("code.rule.sequence.step.invalid", position);
        }
    }

    /**
     * 校验变量编码是内置变量或已声明的业务变量
     *
     * @param declared     可引用的变量编码
     * @param variableCode 变量编码
     * @param position     段的位置，从 1 开始
     * @throws BizException 变量编码为空或未声明时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateVariableCode(Set<String> declared, String variableCode, int position) {
        if (StringUtils.isBlank(variableCode)) {
            throw BizException.i18n("code.rule.variable.required", position);
        }
        if (!declared.contains(variableCode)) {
            throw BizException.i18n("code.rule.variable.unknown", position, variableCode);
        }
    }

    /**
     * 校验有且只有一个流水号段
     *
     * @throws BizException 没有流水号段，或出现多个时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateSequenceCount() {
        int found = 0;
        for (int index = 0; index < segments.size(); index++) {
            if (segments.get(index).type() == CodeSegmentType.SEQUENCE) {
                found++;
                if (found > 1) {
                    throw BizException.i18n("code.rule.sequence.duplicate", index + 1);
                }
            }
        }
        if (found == 0) {
            throw BizException.i18n("code.rule.sequence.required");
        }
    }

    /**
     * 校验日期段覆盖重置周期，并限制周格式与日历年格式的搭配
     *
     * @throws BizException 周格式用于非按周重置、按周重置用了日历年格式，或日期段未覆盖重置周期时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateDates() {
        // 1. 汇总日期段覆盖的字段，检查周格式与日历年格式是否冲突
        Set<TemporalField> covered = new HashSet<>();
        for (int index = 0; index < segments.size(); index++) {
            Segment segment = segments.get(index);
            if (segment.type() != CodeSegmentType.DATE || segment.format() == null) {
                continue;
            }
            CodeDateFormat format = segment.format();
            covered.addAll(format.fields());
            if (resetCycle != CodeResetCycle.WEEK && format.weekOnly()) {
                throw BizException.i18n("code.rule.date.week-only", index + 1);
            }
            if (resetCycle == CodeResetCycle.WEEK && format.fields().contains(ChronoField.YEAR)) {
                throw BizException.i18n("code.rule.date.calendar-year-in-week", index + 1);
            }
        }

        // 2. 日期字段须足以区分重置周期，否则不同周期可能生成相同编号
        if (covered.containsAll(resetCycle.requiredFields())) {
            return;
        }
        String messageKey = switch (resetCycle) {
            case DAY -> "code.rule.date.cover.day";
            case MONTH -> "code.rule.date.cover.month";
            case YEAR -> "code.rule.date.cover.year";
            case WEEK, NONE -> "code.rule.date.cover.week";
        };
        throw BizException.i18n(messageKey);
    }

    /**
     * 校验计数维度已声明、不重复，且以变量值段或映射值段出现在编号中
     *
     * @param declared 可引用的变量编码
     * @throws BizException 维度重复、未声明或未出现在编号中时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateDimensions(Set<String> declared) {
        Set<String> seen = new HashSet<>();
        for (String dimension : sequenceDimensions) {
            if (!seen.add(dimension)) {
                throw BizException.i18n("code.rule.dimension.duplicate", dimension);
            }
            if (!declared.contains(dimension)) {
                throw BizException.i18n("code.rule.dimension.unknown", dimension);
            }
            if (segments.stream().noneMatch(segment -> segment.isVariableBased()
                && dimension.equals(segment.variable()))) {
                throw BizException.i18n("code.rule.dimension.missing-segment", dimension);
            }
        }
    }

    /**
     * 校验两个长度可变的段之间至少隔一个文本段或日期段
     *
     * @throws BizException 两个长度可变的段相邻时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateSeparators() {
        for (int index = 1; index < segments.size(); index++) {
            if (isVariableLength(segments.get(index - 1)) && isVariableLength(segments.get(index))) {
                throw BizException.i18n("code.rule.segments.adjacent-variable", index + 1);
            }
        }
    }

    /**
     * 判断段的输出长度是否可变
     *
     * @param segment 段
     * @return {@code boolean} 长度可变时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private boolean isVariableLength(Segment segment) {
        return switch (segment.type()) {
            case VARIABLE -> true;
            case MAPPING -> segment.mapping().values().stream().filter(Objects::nonNull)
                .map(String::length).distinct().count() > 1;
            case SEQUENCE -> overflowPolicy == CodeOverflowPolicy.EXPAND || !segment.padding();
            case TEXT, DATE -> false;
        };
    }

    /**
     * 累加保存时能确定长度的部分，不能超过最大长度
     * <p>
     * 未设截取长度的变量值和扩位后的流水号保存时无法确定，生成时超长再报错
     *
     * @throws BizException 已确定的部分超过最大长度时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private void validateMaxLength() {
        if (maxLength == null) {
            return;
        }
        int total = segments.stream().mapToInt(SysCodeRule::determinableLength).sum();
        if (total > maxLength) {
            throw BizException.i18n("code.rule.length.exceeded", total, maxLength);
        }
    }

    /**
     * 估算单个段在保存时能确定的最大字符数
     *
     * @param segment 段
     * @return {@code int} 最大字符数，无法确定的按 0 计
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private static int determinableLength(Segment segment) {
        return switch (segment.type()) {
            case TEXT -> codePoints(segment.value());
            case DATE -> segment.format() == null ? 0 : segment.format().length();
            case SEQUENCE -> Math.max(segment.length(), 0);
            case MAPPING -> segment.mapping().values().stream().mapToInt(SysCodeRule::codePoints).max().orElse(0);
            case VARIABLE -> segment.truncateLength() == null ? 0 : Math.max(segment.truncateLength(), 0);
        };
    }

    /**
     * 按字符数计算长度，与 PostgreSQL VARCHAR(n) 一致
     *
     * @param value 文本，可为空
     * @return {@code int} 字符数，为空时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    private static int codePoints(String value) {
        return value == null ? 0 : value.codePointCount(0, value.length());
    }

    /**
     * 编码规则的一段，各种段共用字段，与 type 无关的字段一律为 {@code null}
     *
     * @param type           段种类，无法识别时为 {@code null}，由校验报告
     * @param value          TEXT 段的文本
     * @param format         DATE 段的日期格式，不在白名单内时为 {@code null}，由校验报告
     * @param length         SEQUENCE 段的位数，缺省 0，由校验报告
     * @param start          SEQUENCE 段的起始值，缺省 1
     * @param step           SEQUENCE 段的步长，缺省 1
     * @param padding        SEQUENCE 段是否补零到位数，缺省补零
     * @param variable       VARIABLE、MAPPING 段的变量编码
     * @param truncateLength VARIABLE 段的截取长度，为空不截取
     * @param mapping        MAPPING 段的对照表，键为变量取值，值为输出文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @Builder
    public record Segment(CodeSegmentType type, String value, CodeDateFormat format, Integer length, Long start,
                          Long step, Boolean padding, String variable, Integer truncateLength,
                          Map<String, String> mapping) implements Serializable {

        @Serial
        private static final long serialVersionUID = 8296769890216627676L;

        /**
         * 只保留与段种类相关的字段并补齐流水号段的缺省值，变量编码去掉首尾空白，对照表复制一份防止调用方事后修改
         */
        public Segment {
            boolean sequence = type == CodeSegmentType.SEQUENCE;
            value = type == CodeSegmentType.TEXT ? value : null;
            format = type == CodeSegmentType.DATE ? format : null;
            length = sequence ? Objects.requireNonNullElse(length, 0) : null;
            start = sequence ? Objects.requireNonNullElse(start, 1L) : null;
            step = sequence ? Objects.requireNonNullElse(step, 1L) : null;
            padding = sequence ? BooleanUtils.isNotFalse(padding) : null;
            variable = type == CodeSegmentType.VARIABLE || type == CodeSegmentType.MAPPING
                ? StringUtils.trim(variable) : null;
            truncateLength = type == CodeSegmentType.VARIABLE ? truncateLength : null;
            mapping = type == CodeSegmentType.MAPPING ? CollectionUtils.copyOrderedMap(mapping) : null;
        }

        /**
         * 是否输出变量的值
         *
         * @return {@code boolean} 变量值段或映射值段为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-25
         */
        public boolean isVariableBased() {
            return type == CodeSegmentType.VARIABLE || type == CodeSegmentType.MAPPING;
        }
    }

    /**
     * 平台规则声明的业务变量
     *
     * @param code 变量编码，规则内唯一，例如 billType
     * @param name 变量名称，原文或 i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public record Variable(String code, String name) implements Serializable {

        @Serial
        private static final long serialVersionUID = 5773556930316041959L;

        /**
         * 变量编码去掉首尾空白
         */
        public Variable {
            code = StringUtils.trim(code);
        }
    }
}
