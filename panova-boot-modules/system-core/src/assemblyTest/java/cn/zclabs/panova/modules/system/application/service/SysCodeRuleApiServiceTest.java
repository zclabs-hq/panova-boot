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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeDateSource;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 取号入口测试：业务日期只对业务日期来源的规则生效、工作区取自租户上下文；
 * 变量取值以调用方传入优先，只查规则用到的内置变量，取不到值时报错
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeRuleApiServiceTest {

    /**
     * 规则用例的模拟对象
     */
    private SysCodeRuleService ruleService;
    /**
     * 计数器
     */
    private SysCodeIssuedService counter;
    /**
     * 租户仓储的模拟对象
     */
    private SysTenantRepository tenantRepository;
    /**
     * 组织仓储的模拟对象
     */
    private SysOrgRepository orgRepository;
    /**
     * 部门仓储的模拟对象
     */
    private SysDeptRepository deptRepository;
    /**
     * 被测用例
     */
    private SysCodeRuleApiService service;

    @BeforeEach
    void setUp() {
        ruleService = mock(SysCodeRuleService.class);
        counter = mock(SysCodeIssuedService.class);
        tenantRepository = mock(SysTenantRepository.class);
        orgRepository = mock(SysOrgRepository.class);
        deptRepository = mock(SysDeptRepository.class);
        service = new SysCodeRuleApiService(counter, ruleService, deptRepository, orgRepository, tenantRepository);
        bindSession(UserContext.Session.tenant(7L, 8L, 100L, 200L, null));
        SysTenant tenant = new SysTenant();
        tenant.setCode("ACME");
        when(tenantRepository.findById(7L)).thenReturn(tenant);
        when(orgRepository.findCodeById(100L)).thenReturn("SH");
        when(deptRepository.findCodeById(200L)).thenReturn("D01");
        when(counter.issue(any(), any(), any(), any())).thenReturn("SO202610110001");
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void ignoresTheBusinessDateForACurrentDateRule() {
        stubRule(CodeDateSource.CURRENT_DATE);

        service.next(CodeRules.SALES_ORDER, Map.of(), LocalDate.of(2020, 1, 2));

        assertEquals(LocalDate.now(TimeZones.DEFAULT_ZONE), capturedDate());
    }

    @Test
    void usesTheBusinessDateForABusinessDateRule() {
        stubRule(CodeDateSource.BUSINESS_DATE);

        service.next(CodeRules.SALES_ORDER, Map.of(), LocalDate.of(2020, 1, 2));

        assertEquals(LocalDate.of(2020, 1, 2), capturedDate());
    }

    @Test
    void fallsBackToTodayWithoutABusinessDate() {
        stubRule(CodeDateSource.BUSINESS_DATE);

        service.next(CodeRules.SALES_ORDER, Map.of());

        assertEquals(LocalDate.now(TimeZones.DEFAULT_ZONE), capturedDate());
    }

    @Test
    void batchReusesRuleAndBuiltInsWithoutOverwritingRowValues() {
        SysCodeRule rule = SysCodeRuleBuilder.rule().ruleCode(CodeRules.SALES_ORDER)
            .variable(CodeVariables.ORG_CODE).sequence(4).resetCycle(CodeResetCycle.NONE)
            .dateSource(CodeDateSource.CURRENT_DATE).build();
        when(ruleService.getEffectiveRule(7L, CodeRules.SALES_ORDER)).thenReturn(rule);
        when(counter.issue(any(), any(), any(), any())).thenReturn("SH0001", "BJ0002", "SH0003");

        assertEquals(List.of("SH0001", "BJ0002", "SH0003"), service.nextBatch(CodeRules.SALES_ORDER,
            List.of(Map.of(), Map.of(CodeVariables.ORG_CODE, "BJ"), Map.of())));
        verify(ruleService).getEffectiveRule(7L, CodeRules.SALES_ORDER);
        verify(orgRepository).findCodeById(100L);
        verify(counter).issue(eq(7L), eq(rule), any(), eq(Map.of(CodeVariables.ORG_CODE, "BJ")));
    }

    @Test
    void takesNumbersInTheCurrentWorkspace() {
        stubRule(CodeDateSource.CURRENT_DATE);

        service.next(CodeRules.SALES_ORDER);

        verify(counter).issue(eq(7L), any(SysCodeRule.class), any(LocalDate.class), any());
    }

    @Test
    void readsTheBuiltInVariablesTheRuleUses() {
        Map<String, String> values = issuedValues(Map.of(), CodeVariables.ORG_CODE, CodeVariables.DEPT_CODE,
            CodeVariables.TENANT_CODE);

        assertEquals(Map.of(CodeVariables.ORG_CODE, "SH", CodeVariables.DEPT_CODE, "D01",
            CodeVariables.TENANT_CODE, "ACME"), values);
    }

    @Test
    void doesNotQueryVariablesTheRuleDoesNotUse() {
        Map<String, String> values = issuedValues(Map.of(CodeVariables.BILL_TYPE, "NORMAL"), CodeVariables.BILL_TYPE);

        assertEquals(Map.of(CodeVariables.BILL_TYPE, "NORMAL"), values);
        verifyNoInteractions(orgRepository, deptRepository, tenantRepository);
    }

    @Test
    void aCallerSuppliedValueWins() {
        Map<String, String> values = issuedValues(Map.of(CodeVariables.ORG_CODE, "BJ"), CodeVariables.ORG_CODE);

        assertEquals("BJ", values.get(CodeVariables.ORG_CODE));
        verifyNoInteractions(orgRepository);
    }

    @Test
    void leavesAMissingBusinessVariableOut() {
        Map<String, String> values = issuedValues(null, CodeVariables.BILL_TYPE);

        assertTrue(values.isEmpty());
    }

    @Test
    void failsWhenTheSessionHasNoOrg() {
        bindSession(UserContext.Session.tenant(7L, 8L, null, null, null));

        BizException ex = assertThrows(BizException.class, () -> issuedValues(Map.of(), CodeVariables.ORG_CODE));

        assertEquals("code.rule.variable.value-required", ex.getMessageKey());
        verify(counter, never()).issue(any(), any(), any(), any());
    }

    @Test
    void workspaceOnlySessionStillProvidesTenantCode() {
        WorkspaceTestSupport.enter(7L);

        Map<String, String> values = issuedValues(Map.of(), CodeVariables.TENANT_CODE);

        assertEquals("ACME", values.get(CodeVariables.TENANT_CODE));
    }

    @Test
    void platformHasNoTenantCode() {
        bindSession(UserContext.Session.platform());

        assertThrows(BizException.class, () -> issuedValues(Map.of(), CodeVariables.TENANT_CODE));
    }

    private static void bindSession(UserContext.Session session) {
        UserContextHolder.set(UserContext.ofSystem().withSession(session));
    }

    private LocalDate capturedDate() {
        var date = forClass(LocalDate.class);
        verify(counter).issue(any(), any(SysCodeRule.class), date.capture(), any());
        return date.getValue();
    }

    private void stubRule(CodeDateSource dateSource) {
        SysCodeRule rule = SysCodeRuleBuilder.rule().ruleCode(CodeRules.SALES_ORDER).text("SO")
            .date(CodeDateFormat.YYYYMMDD).sequence(4).resetCycle(CodeResetCycle.DAY).dateSource(dateSource).build();
        when(ruleService.getEffectiveRule(any(), eq(CodeRules.SALES_ORDER))).thenReturn(rule);
    }

    /**
     * 按用到这些变量的规则取号，返回交给计数器的变量取值
     *
     * @param provided  调用方传入的变量，可为空
     * @param variables 规则用到的变量编码
     * @return {@link Map} 交给计数器的变量取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    @SuppressWarnings("unchecked")
    private Map<String, String> issuedValues(Map<String, String> provided, String... variables) {
        SysCodeRuleBuilder builder = SysCodeRuleBuilder.rule().ruleCode(CodeRules.SALES_ORDER).text("SO");
        for (String variable : variables) {
            builder.variable(variable);
        }
        SysCodeRule rule = builder.sequence(4).resetCycle(CodeResetCycle.NONE)
            .dateSource(CodeDateSource.CURRENT_DATE).build();
        when(ruleService.getEffectiveRule(any(), eq(CodeRules.SALES_ORDER))).thenReturn(rule);

        service.next(CodeRules.SALES_ORDER, provided);

        var values = forClass(Map.class);
        verify(counter).issue(eq(7L), eq(rule), any(LocalDate.class), values.capture());
        return values.getValue();
    }
}
