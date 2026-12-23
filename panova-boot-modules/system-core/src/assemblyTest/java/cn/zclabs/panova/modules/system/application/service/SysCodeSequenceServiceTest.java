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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.application.assembler.SysCodeSequenceAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeSequenceSetDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeSequenceVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeSequence;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeSequenceRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;
import cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 编码计数测试：只调大合并、计数键校验、下一个编号还原
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeSequenceServiceTest {

    /**
     * 规则编码
     */
    private static final String CODE = CodeRules.SALES_ORDER;

    /**
     * 仓储的模拟对象
     */
    private SysCodeSequenceRepository repository;
    /**
     * 规则用例的模拟对象
     */
    private SysCodeRuleService ruleService;
    /**
     * 被测用例
     */
    private SysCodeSequenceService service;

    @BeforeEach
    void setUp() {
        repository = mock(SysCodeSequenceRepository.class);
        ruleService = mock(SysCodeRuleService.class);
        service = new SysCodeSequenceService(repository, mock(OperationLogRecorder.class, RETURNS_MOCKS), ruleService,
            new SysCodeSequenceAssemblerImpl());
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        SysCodeRule rule = SysCodeRuleBuilder.rule().ruleCode(CODE).text("SO").date(CodeDateFormat.YYYYMMDD)
            .sequence(4).resetCycle(CodeResetCycle.DAY).build();
        when(ruleService.getWorkspaceTenantId(any())).thenAnswer(invocation -> invocation.getArgument(0));
        when(ruleService.getEffectiveRule(7L, CODE)).thenReturn(rule);
    }

    @Test
    void mergesDuplicateKeysKeepingTheLargerValue() {
        when(repository.saveOrRaiseAll(eq(7L), eq(CODE), any())).thenReturn(List.of());

        service.updateSequences(7L, new SysCodeSequenceSetDTO(CODE, List.of(
            new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 5L),
            new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 9L),
            new SysCodeSequenceSetDTO.Item("20261012", Map.of(), 1L))));

        ArgumentCaptor<List<SysCodeSequence>> rows = ArgumentCaptor.captor();
        verify(repository).findCurrentValues(7L, CODE, List.of(new CodeSequenceKey(7L, CODE, "20261011", Map.of()),
            new CodeSequenceKey(7L, CODE, "20261012", Map.of())));
        verify(repository).saveOrRaiseAll(eq(7L), eq(CODE), rows.capture());
        List<SysCodeSequence> merged = rows.getValue();
        assertEquals(2, merged.size());
        assertEquals(9L, merged.getFirst().getCurrentValue());
        assertEquals("20261012", merged.getLast().getPeriodValue());
    }

    @Test
    void returnsTheNextCodeOfEachRow() {
        when(repository.saveOrRaiseAll(eq(7L), eq(CODE), any())).thenReturn(
            List.of(new SysCodeSequence("20261011", Map.of(), 420, Instant.EPOCH)));

        List<SysCodeSequenceVO> result = service.updateSequences(7L, new SysCodeSequenceSetDTO(CODE, List.of(
            new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 420L))));

        assertEquals("SO202610110421", result.getFirst().nextCode());
    }

    @Test
    void rejectsAPeriodThatDoesNotMatchTheResetCycle() {
        BizException ex = assertThrows(BizException.class, () -> service.updateSequences(7L,
            new SysCodeSequenceSetDTO(CODE, List.of(new SysCodeSequenceSetDTO.Item("202610", Map.of(), 1L)))));

        assertEquals("code.rule.sequence.period.invalid", ex.getMessageKey());
        verify(repository, never()).saveOrRaiseAll(any(), any(), any());
    }

    @Test
    void rejectsDimensionsTheRuleDoesNotCountBy() {
        BizException ex = assertThrows(BizException.class, () -> service.updateSequences(7L,
            new SysCodeSequenceSetDTO(CODE, List.of(
                new SysCodeSequenceSetDTO.Item("20261011", Map.of(CodeVariables.ORG_CODE, "SH"), 1L)))));

        assertEquals("code.rule.sequence.dimension.invalid", ex.getMessageKey());
    }

    @Test
    void rejectsAValueLowerThanTheStoredOne() {
        CodeSequenceKey key = new CodeSequenceKey(7L, CODE, "20261011", Map.of());
        when(repository.findCurrentValues(eq(7L), eq(CODE), any())).thenReturn(Map.of(key, 500L));

        BizException ex = assertThrows(BizException.class, () -> service.updateSequences(7L,
            new SysCodeSequenceSetDTO(CODE, List.of(new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 600L),
                new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 400L)))));

        assertEquals("code.rule.sequence.value.lower", ex.getMessageKey());
        verify(repository, never()).saveOrRaiseAll(any(), any(), any());
    }

    @Test
    void rejectsAnEarlierDecreaseBeforeAnInvalidPeriod() {
        CodeSequenceKey key = new CodeSequenceKey(7L, CODE, "20261011", Map.of());
        when(repository.findCurrentValues(7L, CODE, List.of(key))).thenReturn(Map.of(key, 500L));

        BizException ex = assertThrows(BizException.class, () -> service.updateSequences(7L,
            new SysCodeSequenceSetDTO(CODE, List.of(new SysCodeSequenceSetDTO.Item("20261011", Map.of(), 400L),
                new SysCodeSequenceSetDTO.Item("202610", Map.of(), 1L)))));

        assertEquals("code.rule.sequence.value.lower", ex.getMessageKey());
        verify(repository, never()).saveOrRaiseAll(any(), any(), any());
    }

    @Test
    void rejectsNegativeAndOversizedValues() {
        assertEquals("code.rule.sequence.value.invalid", assertThrows(BizException.class,
            () -> service.updateSequences(7L, new SysCodeSequenceSetDTO(CODE, List.of(
                new SysCodeSequenceSetDTO.Item("20261011", Map.of(), -1L))))).getMessageKey());
        assertEquals("code.rule.sequence.value.invalid", assertThrows(BizException.class,
            () -> service.updateSequences(7L, new SysCodeSequenceSetDTO(CODE, List.of(
                new SysCodeSequenceSetDTO.Item("20261011", Map.of(), Long.MAX_VALUE))))).getMessageKey());
    }

    @Test
    void listsRowsWithoutANextCodeWhenTheRuleIsUnusable() {
        when(ruleService.getEffectiveRule(8L, CODE)).thenThrow(BizException.i18n("code.rule.disabled", CODE));
        when(repository.findRecentByRuleCode(eq(8L), eq(CODE), anyInt()))
            .thenReturn(List.of(new SysCodeSequence("20261011", Map.of(), 3, Instant.EPOCH)));

        List<SysCodeSequenceVO> result = service.listSequences(8L, CODE);

        assertEquals(1, result.size());
        assertNull(result.getFirst().nextCode());
    }
}
