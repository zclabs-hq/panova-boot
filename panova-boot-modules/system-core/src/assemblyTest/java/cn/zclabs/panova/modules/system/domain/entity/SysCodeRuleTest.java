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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeOverflowPolicy;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder.rule;
import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 编码规则测试：校验、渲染、预览占位与序号容量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeRuleTest {

    /**
     * 测试用业务日期
     */
    private static final LocalDate DATE = LocalDate.of(2026, 10, 11);

    private static void assertInvalid(SysCodeRuleBuilder builder, String messageKey) {
        BizException exception = assertThrows(BizException.class, () -> builder.build().validate());

        assertEquals(messageKey, exception.getMessageKey());
    }

    private static BizException renderFailure(SysCodeRule rule, Map<String, String> values, long sequence) {
        return assertThrows(BizException.class, () -> rule.render(DATE, values, sequence));
    }

    @Test
    void validRuleWithDatePrefixAndSequencePasses() {
        assertDoesNotThrow(() -> rule().text("SO").date(CodeDateFormat.YYYYMMDD).sequence(4)
            .resetCycle(CodeResetCycle.DAY).build().validate());
    }

    @Test
    void emptySegmentsAreRejected() {
        assertInvalid(rule(), "code.rule.segments.empty");
    }

    @Test
    void missingSequenceIsRejected() {
        assertInvalid(rule().text("SO"), "code.rule.sequence.required");
    }

    @Test
    void duplicateSequenceIsRejectedWithPosition() {
        BizException exception = assertThrows(BizException.class,
            () -> rule().sequence(3).text("-").sequence(3).build().validate());

        assertEquals("code.rule.sequence.duplicate", exception.getMessageKey());
        assertEquals(3, exception.getMessageArgs()[0]);
    }

    @Test
    void sequenceLengthOutOfRangeIsRejected() {
        assertInvalid(rule().sequence(19), "code.rule.sequence.length.invalid");
        assertInvalid(rule().sequence(0), "code.rule.sequence.length.invalid");
    }

    @Test
    void sequenceStartAndStepMustBePositiveAndFit() {
        assertInvalid(rule().sequence(3, 0, 1, true), "code.rule.sequence.start.invalid");
        assertInvalid(rule().sequence(3, 1000, 1, true), "code.rule.sequence.start.invalid");
        assertInvalid(rule().sequence(3, 1, 0, true), "code.rule.sequence.step.invalid");
        assertInvalid(rule().sequence(3, 1, 1000, true), "code.rule.sequence.step.invalid");
    }

    @Test
    void emptyTextIsRejected() {
        assertInvalid(rule().text("").sequence(3), "code.rule.text.required");
    }

    @Test
    void unknownVariableIsRejectedWithPositionAndCode() {
        BizException exception = assertThrows(BizException.class,
            () -> rule().text("A").variable("nope").sequence(3).build().validate());

        assertEquals("code.rule.variable.unknown", exception.getMessageKey());
        assertEquals(2, exception.getMessageArgs()[0]);
        assertEquals("nope", exception.getMessageArgs()[1]);
    }

    @Test
    void builtInVariablesNeedNoDeclaration() {
        assertDoesNotThrow(() -> rule().variable(CodeVariables.ORG_CODE).text("-").sequence(3).build().validate());
    }

    @Test
    void truncateLengthMustBePositive() {
        assertInvalid(rule().variable(CodeVariables.BILL_TYPE, 0).text("-").sequence(3), "code.rule.variable.truncate.invalid");
    }

    @Test
    void mappingMustBeNonEmptyWithValidEntries() {
        assertInvalid(rule().mapping(CodeVariables.BILL_TYPE, Map.of()).text("-").sequence(3),
            "code.rule.mapping.empty");
        assertInvalid(rule().mapping(CodeVariables.BILL_TYPE, Map.of("A", "")).text("-").sequence(3),
            "code.rule.mapping.entry.invalid");
    }

    @Test
    void adjacentVariableLengthSegmentsNeedSeparator() {
        assertInvalid(rule().variable(CodeVariables.BILL_TYPE).variable("category").text("-").sequence(3),
            "code.rule.segments.adjacent-variable");
        assertInvalid(rule().variable(CodeVariables.BILL_TYPE).sequence(3), "code.rule.segments.adjacent-variable");
        assertDoesNotThrow(() -> rule().variable(CodeVariables.BILL_TYPE).text("-").sequence(3).build().validate());
    }

    @Test
    void paddedRejectSequenceIsFixedLengthSoNoSeparatorNeeded() {
        assertDoesNotThrow(() -> rule().variable(CodeVariables.BILL_TYPE).sequence(3).overflowPolicy(CodeOverflowPolicy.REJECT)
            .build().validate());
    }

    @Test
    void weekFormatsRequireWeekCycle() {
        assertInvalid(rule().date(CodeDateFormat.WEEK).sequence(3), "code.rule.date.week-only");
        assertDoesNotThrow(() -> rule().date(CodeDateFormat.WEEK_YEAR).date(CodeDateFormat.WEEK).sequence(3)
            .resetCycle(CodeResetCycle.WEEK).build().validate());
    }

    @Test
    void calendarYearIsRejectedUnderWeekCycle() {
        assertInvalid(rule().date(CodeDateFormat.YYYY).date(CodeDateFormat.WEEK).sequence(3)
            .resetCycle(CodeResetCycle.WEEK), "code.rule.date.calendar-year-in-week");
    }

    @Test
    void resetCycleMustBeCoveredByDateSegments() {
        assertInvalid(rule().date(CodeDateFormat.YYYY).sequence(3).resetCycle(CodeResetCycle.MONTH),
            "code.rule.date.cover.month");
        assertInvalid(rule().date(CodeDateFormat.YYYYMM).sequence(3).resetCycle(CodeResetCycle.DAY),
            "code.rule.date.cover.day");
        assertInvalid(rule().sequence(3).resetCycle(CodeResetCycle.YEAR), "code.rule.date.cover.year");
        assertInvalid(rule().date(CodeDateFormat.WEEK_YEAR).sequence(3).resetCycle(CodeResetCycle.WEEK),
            "code.rule.date.cover.week");
        assertDoesNotThrow(() -> rule().date(CodeDateFormat.YY).date(CodeDateFormat.MM).sequence(3)
            .resetCycle(CodeResetCycle.MONTH).build().validate());
    }

    @Test
    void dimensionsMustBeUniqueDeclaredAndUsedBySegment() {
        assertInvalid(rule().variable(CodeVariables.BILL_TYPE).text("-").sequence(3).sequenceDimensions(CodeVariables.BILL_TYPE, CodeVariables.BILL_TYPE),
            "code.rule.dimension.duplicate");
        assertInvalid(rule().text("A").sequence(3).sequenceDimensions("nope"), "code.rule.dimension.unknown");
        assertInvalid(rule().text("A").sequence(3).sequenceDimensions(CodeVariables.BILL_TYPE),
            "code.rule.dimension.missing-segment");
        assertInvalid(rule().text("A").sequence(3).sequenceDimensions(" "), "code.rule.dimension.blank");
        assertDoesNotThrow(() -> rule().variable(CodeVariables.BILL_TYPE).text("-").sequence(3).sequenceDimensions(CodeVariables.BILL_TYPE)
            .build().validate());
    }

    @Test
    void determinableLengthOverMaxLengthIsRejected() {
        BizException exception = assertThrows(BizException.class,
            () -> rule().text("ABCDEFGH").sequence(4).maxLength(10).build().validate());

        assertEquals("code.rule.length.exceeded", exception.getMessageKey());
        assertEquals(12, exception.getMessageArgs()[0]);
        assertEquals(10, exception.getMessageArgs()[1]);
    }

    @Test
    void platformDefinitionIsChecked() {
        assertInvalid(rule().text("A").sequence(3).maxLength(0), "code.rule.max-length.invalid");
        assertInvalid(rule().text("A").sequence(3).maxLength(256), "code.rule.max-length.invalid");
        assertInvalid(rule().text("A").sequence(3).maxLength(null), "code.rule.max-length.invalid");
        SysCodeRule noName = rule().text("A").sequence(3).build();
        noName.setRuleName(" ");
        assertEquals("code.rule.name.required",
            assertThrows(BizException.class, noName::validate).getMessageKey());
    }

    @Test
    void variableDefinitionsMustBeUniqueAndNotBuiltIn() {
        SysCodeRule duplicate = rule().text("A").sequence(3).build();
        duplicate.setVariables(List.of(new SysCodeRule.Variable("x", "n"),
            new SysCodeRule.Variable("x", "n")));
        SysCodeRule builtIn = rule().text("A").sequence(3).build();
        builtIn.setVariables(List.of(new SysCodeRule.Variable(CodeVariables.ORG_CODE, "n")));
        SysCodeRule noName = rule().text("A").sequence(3).build();
        noName.setVariables(List.of(new SysCodeRule.Variable("x", " ")));
        SysCodeRule noCode = rule().text("A").sequence(3).build();
        noCode.setVariables(List.of(new SysCodeRule.Variable(" ", "n")));

        assertEquals("code.rule.variable.code.duplicate",
            assertThrows(BizException.class, duplicate::validate).getMessageKey());
        assertEquals("code.rule.variable.code.duplicate",
            assertThrows(BizException.class, builtIn::validate).getMessageKey());
        assertEquals("code.rule.variable.name.required",
            assertThrows(BizException.class, noName::validate).getMessageKey());
        assertEquals("code.rule.variable.code.required",
            assertThrows(BizException.class, noCode::validate).getMessageKey());
    }

    @Test
    void tenantRuleSkipsDefinitionButValidatesConfig() {
        SysCodeRule tenant = rule().tenantId(9L).text("A").sequence(3).build();

        assertDoesNotThrow(tenant::validate);
        SysCodeRule invalid = rule().tenantId(9L).text("A").build();
        assertEquals("code.rule.sequence.required",
            assertThrows(BizException.class, invalid::validate).getMessageKey());
    }

    @Test
    void invalidStatusIsRejected() {
        assertInvalid(rule().text("A").sequence(3).status(7), "common.status.invalid");
    }

    @Test
    void inheritDefinitionCopiesNameLengthAndVariables() {
        SysCodeRule platform = rule().text("A").sequence(3).maxLength(20).build();
        SysCodeRule tenant = rule().tenantId(9L).text("B").sequence(3).build();

        tenant.inheritDefinition(platform);

        assertEquals(platform.getRuleName(), tenant.getRuleName());
        assertEquals(20, tenant.getMaxLength());
        assertEquals(platform.getVariables(), tenant.getVariables());
    }

    @Test
    void rendersPaddedSequenceWithDateAndText() {
        SysCodeRule rule = rule().text("SO").date(CodeDateFormat.YYYYMMDD).sequence(4).build();

        assertEquals("SO202610110007", rule.render(DATE, Map.of(), 7));
    }

    @Test
    void rendersUnpaddedSequence() {
        SysCodeRule rule = rule().text("SO-").sequence(4, 1, 1, false).build();

        assertEquals("SO-7", rule.render(DATE, Map.of(), 7));
    }

    @Test
    void expandPolicyWidensSequenceBeyondLength() {
        SysCodeRule rule = rule().text("SO-").sequence(2).build();

        assertEquals("SO-123", rule.render(DATE, Map.of(), 123));
    }

    @Test
    void rejectPolicyFailsWhenSequenceOverflows() {
        SysCodeRule rule = rule().text("SO-").sequence(2).overflowPolicy(CodeOverflowPolicy.REJECT).build();

        assertEquals("SO-99", rule.render(DATE, Map.of(), 99));
        assertEquals("code.rule.sequence.exhausted", renderFailure(rule, Map.of(), 100).getMessageKey());
    }

    @Test
    void generatedCodeLongerThanMaxLengthIsRejected() {
        SysCodeRule rule = rule().text("SO-").sequence(2).maxLength(5).build();

        assertEquals("SO-12", rule.render(DATE, Map.of(), 12));
        BizException exception = renderFailure(rule, Map.of(), 123);
        assertEquals("code.rule.generated.too-long", exception.getMessageKey());
        assertEquals(5, exception.getMessageArgs()[1]);
    }

    @Test
    void rendersVariableWithTruncation() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE, 2).text("-").sequence(3).build();

        assertEquals("AB-001", rule.render(DATE, Map.of(CodeVariables.BILL_TYPE, "ABCD"), 1));
        assertEquals("A-001", rule.render(DATE, Map.of(CodeVariables.BILL_TYPE, "A"), 1));
    }

    @Test
    void truncationCountsCodePointsNotChars() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE, 2).text("-").sequence(3).build();

        assertEquals("😀😁-001", rule.render(DATE,
            Map.of(CodeVariables.BILL_TYPE, "😀😁😂"), 1));
    }

    @Test
    void missingVariableValueFailsRender() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE).text("-").sequence(3).build();

        BizException exception = renderFailure(rule, Map.of(), 1);

        assertEquals("code.rule.variable.value-required", exception.getMessageKey());
        assertEquals(CodeVariables.BILL_TYPE, exception.getMessageArgs()[1]);
        assertEquals("code.rule.variable.value-required", renderFailure(rule, null, 1).getMessageKey());
    }

    @Test
    void mappingReplacesValueAndFailsOnUnknownKey() {
        SysCodeRule rule = rule().mapping("category", Map.of("A", "01", "B", "02")).text("-").sequence(3).build();

        assertEquals("02-005", rule.render(DATE, Map.of("category", "B"), 5));
        BizException exception = renderFailure(rule, Map.of("category", "Z"), 5);
        assertEquals("code.rule.mapping.missing", exception.getMessageKey());
        assertEquals("Z", exception.getMessageArgs()[2]);
    }

    @Test
    void previewKeepsPlaceholdersForMissingVariables() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE).text("-").mapping("category", Map.of("A", "01"))
            .text("-").sequence(3).build();

        assertEquals("{billType}-{category}-001", rule.renderPreview(DATE, Map.of(), 1));
        assertEquals("SO-01-001", rule.renderPreview(DATE, Map.of(CodeVariables.BILL_TYPE, "SO", "category", "A"), 1));
    }

    @Test
    void previewStillFailsOnUnknownMappingKey() {
        SysCodeRule rule = rule().mapping("category", Map.of("A", "01")).text("-").sequence(3).build();

        assertEquals("code.rule.mapping.missing",
            assertThrows(BizException.class, () -> rule.renderPreview(DATE, Map.of("category", "Z"), 1))
                .getMessageKey());
    }

    @Test
    void renderFromOutputsUsesPrecomputedOutputsAndPlaceholders() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE, 1).text("-").sequence(3).build();

        assertEquals("S-002", rule.renderFromOutputs(DATE, Map.of(CodeVariables.BILL_TYPE, "S"), 2));
        assertEquals("{billType}-002", rule.renderFromOutputs(DATE, Map.of(), 2));
    }

    @Test
    void dimensionOutputsApplyTruncationAndMapping() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE, 2).text("-")
            .mapping("category", Map.of("A", "01")).text("-").sequence(3)
            .sequenceDimensions(CodeVariables.BILL_TYPE, "category").build();

        assertEquals(Map.of(CodeVariables.BILL_TYPE, "AB", "category", "01"),
            rule.dimensionOutputs(Map.of(CodeVariables.BILL_TYPE, "ABCD", "category", "A")));
    }

    @Test
    void dimensionOutputsFailForMissingValueOrMapping() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE).text("-").sequence(3).sequenceDimensions(CodeVariables.BILL_TYPE).build();

        assertEquals("code.rule.variable.value-required",
            assertThrows(BizException.class, () -> rule.dimensionOutputs(Map.of())).getMessageKey());
    }

    @Test
    void dimensionOutputsFailWithoutSequenceSegment() {
        SysCodeRule rule = rule().text("A").build();

        assertEquals("code.rule.incompatible",
            assertThrows(BizException.class, () -> rule.dimensionOutputs(Map.of())).getMessageKey());
    }

    @Test
    void usedVariablesCollectSegmentsAndDimensions() {
        SysCodeRule rule = rule().variable(CodeVariables.BILL_TYPE).text("-").mapping("category", Map.of("A", "01"))
            .text("-").variable(CodeVariables.ORG_CODE).text("-").sequence(3)
            .sequenceDimensions(CodeVariables.BILL_TYPE).build();

        assertEquals(Set.of(CodeVariables.BILL_TYPE, "category", CodeVariables.ORG_CODE), rule.usedVariables());
    }

    @Test
    void capacityFollowsLengthStartAndStep() {
        assertEquals(999L, rule().sequence(3).build().sequenceCapacity());
        assertEquals(499L, rule().sequence(3, 2, 2, true).build().sequenceCapacity());
        assertEquals(1L, rule().sequence(1, 9, 1, true).build().sequenceCapacity());
        assertEquals(0L, rule().sequence(1, 10, 1, true).build().sequenceCapacity());
        assertNull(rule().text("A").build().sequenceCapacity());
        assertNull(rule().sequence(19).build().sequenceCapacity());
    }

    @Test
    void maxSequenceValueIsAllNines() {
        assertEquals(9L, SysCodeRule.maxSequenceValue(1));
        assertEquals(999_999_999_999_999_999L, SysCodeRule.maxSequenceValue(SysCodeRule.MAX_SEQUENCE_LENGTH));
    }

    @Test
    void periodValueDelegatesToResetCycle() {
        SysCodeRule rule = rule().date(CodeDateFormat.YYYYMM).sequence(3).resetCycle(CodeResetCycle.MONTH).build();

        assertEquals("202610", rule.periodValue(DATE));
    }
}
