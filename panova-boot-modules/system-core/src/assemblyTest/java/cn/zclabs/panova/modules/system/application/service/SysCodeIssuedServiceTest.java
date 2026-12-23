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
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeIssuedRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.CodeSequenceKey;
import cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.TransactionStatus;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 已发编号与取号测试，覆盖递增登记、跳号重取、连续跳号上限和独立事务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeIssuedServiceTest {

    /**
     * 测试用业务日期
     */
    private static final LocalDate DATE = LocalDate.of(2026, 10, 11);

    /**
     * 计数用例的模拟对象
     */
    private SysCodeSequenceService sequences;
    /**
     * 已发编号仓储的模拟对象
     */
    private SysCodeIssuedRepository issued;
    /**
     * 事务管理器的模拟对象
     */
    private PlatformTransactionManager transactionManager;
    /**
     * 计数器
     */
    private SysCodeIssuedService counter;
    /**
     * 测试用规则
     */
    private SysCodeRule rule;
    /**
     * 模拟的当前计数值
     */
    private long current;
    /**
     * 已登记过的编号
     */
    private Set<String> alreadyIssued;

    @BeforeEach
    void setUp() {
        sequences = mock(SysCodeSequenceService.class);
        issued = mock(SysCodeIssuedRepository.class);
        transactionManager = mock(PlatformTransactionManager.class);
        when(transactionManager.getTransaction(any())).thenReturn(mock(TransactionStatus.class));
        counter = new SysCodeIssuedService(sequences, issued, mock(SysCodeRuleService.class), transactionManager);
        rule = SysCodeRuleBuilder.rule().ruleCode(CodeRules.SALES_ORDER).text("SO").date(CodeDateFormat.YYYYMMDD)
            .sequence(4).resetCycle(CodeResetCycle.DAY).build();
        current = 0;
        alreadyIssued = new HashSet<>();
        when(sequences.createOrAdvance(any(), anyLong(), anyLong()))
            .thenAnswer(invocation -> {
                long delta = invocation.getArgument(2);
                current += delta;
                return current;
            });
        when(issued.saveIgnoreDuplicate(any(), anyString(), anyString()))
            .thenAnswer(invocation -> alreadyIssued.add(invocation.getArgument(2)));
    }

    @Test
    void issuesTheNextNumber() {
        assertEquals("SO202610110001", counter.issue(7L, rule, DATE, Map.of()));
        assertEquals("SO202610110002", counter.issue(7L, rule, DATE, Map.of()));

        verify(sequences, times(2)).createOrAdvance(
            new CodeSequenceKey(7L, CodeRules.SALES_ORDER, "20261011", Map.of()), 1L, 1L);
        verify(issued).saveIgnoreDuplicate(7L, CodeRules.SALES_ORDER, "SO202610110001");
    }

    @Test
    void usesANewTransactionForEveryAttempt() {
        counter.issue(null, rule, DATE, Map.of());

        var definition = forClass(TransactionDefinition.class);
        verify(transactionManager).getTransaction(definition.capture());
        assertEquals(TransactionDefinition.PROPAGATION_REQUIRES_NEW, definition.getValue().getPropagationBehavior());
        verify(transactionManager).commit(any());
    }

    @Test
    void skipsIssuedCodesAndRetries() {
        alreadyIssued.add("SO202610110001");
        alreadyIssued.add("SO202610110002");

        assertEquals("SO202610110003", counter.issue(null, rule, DATE, Map.of()));

        verify(sequences, times(3)).createOrAdvance(
            new CodeSequenceKey(null, CodeRules.SALES_ORDER, "20261011", Map.of()), 1L, 1L);
        verify(transactionManager, times(3)).getTransaction(any());
    }

    @Test
    void rejectsAfterTooManyConsecutiveSkips() {
        for (int i = 1; i <= SysCodeIssuedService.MAX_CONSECUTIVE_SKIPS + 1; i++) {
            alreadyIssued.add("SO20261011%04d".formatted(i));
        }

        BizException ex = assertThrows(BizException.class, () -> counter.issue(null, rule, DATE, Map.of()));

        assertEquals("code.rule.skip.limit", ex.getMessageKey());
    }

    @Test
    void acceptsASkipRunAtTheLimit() {
        for (int i = 1; i <= SysCodeIssuedService.MAX_CONSECUTIVE_SKIPS; i++) {
            alreadyIssued.add("SO20261011%04d".formatted(i));
        }

        assertEquals("SO202610111001", counter.issue(null, rule, DATE, Map.of()));
    }
}
