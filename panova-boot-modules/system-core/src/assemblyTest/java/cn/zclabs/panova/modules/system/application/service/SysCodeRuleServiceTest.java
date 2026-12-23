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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.coderule.CodeRules;
import cn.zclabs.panova.modules.system.api.coderule.CodeVariables;
import cn.zclabs.panova.modules.system.api.enums.CodeResetCycle;
import cn.zclabs.panova.modules.system.application.assembler.SysCodeRuleAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysCodeRuleAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRuleConfigDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRuleCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRulePreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeRuleUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeTenantRuleCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeTenantRuleUpdateDTO;
import cn.zclabs.panova.modules.system.application.dto.coderule.SysCodeVariableDTO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeRulePreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.coderule.SysCodeVariableVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCodeRule;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.enums.CodeDateFormat;
import cn.zclabs.panova.modules.system.domain.repository.SysCodeRuleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.support.SysCodeRuleBuilder;
import org.apache.commons.lang3.StringUtils;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.dao.DuplicateKeyException;

import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentCaptor.forClass;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doCallRealMethod;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 编码规则用例测试：生效规则、租户规则新增与复制、级联删除、保存校验、预览
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
class SysCodeRuleServiceTest {

    /**
     * 测试用租户 ID
     */
    private static final long TENANT = 7L;
    /**
     * 规则编码
     */
    private static final String CODE = CodeRules.SALES_ORDER;

    /**
     * 被测转换器
     */
    private final SysCodeRuleAssembler assembler = new SysCodeRuleAssemblerImpl();
    /**
     * 仓储的模拟对象
     */
    private SysCodeRuleRepository repository;
    /**
     * 被测用例
     */
    private SysCodeRuleService service;

    /**
     * 租户仓储的模拟对象
     */
    private SysTenantRepository tenantRepository;

    @BeforeEach
    void setUp() {
        repository = mock(SysCodeRuleRepository.class);
        tenantRepository = mock(SysTenantRepository.class);
        service = spy(new SysCodeRuleService(repository, tenantRepository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS), assembler));
        doAnswer(invocation -> invocation.getArgument(0)).when(service).getWorkspaceTenantId(any());
    }

    @Test
    void tenantWorkspaceUsesTheSessionTenant() {
        doCallRealMethod().when(service).getWorkspaceTenantId(any());

        Long picked = UserContextHolder.callInWorkspace(9L, () -> service.getWorkspaceTenantId(7L));

        assertEquals(9L, picked);
    }

    @Test
    void platformWorkspaceChecksTheRequestedTenantExists() {
        doCallRealMethod().when(service).getWorkspaceTenantId(any());
        when(tenantRepository.findById(7L)).thenReturn(mock(SysTenant.class));

        assertEquals(7L, UserContextHolder.callInPlatform(() -> service.getWorkspaceTenantId(7L)));
        assertThrows(BizException.class,
            () -> UserContextHolder.callInPlatform(() -> service.getWorkspaceTenantId(8L)));
    }

    @Test
    void platformUsesThePlatformRule() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));

        SysCodeRule effective = service.getEffectiveRule(null, CODE);

        assertFalse(effective.isTenantRule());
        assertEquals(32, effective.getMaxLength());
        assertTrue(effective.declaredVariableCodes().contains(CodeVariables.BILL_TYPE));
    }

    @Test
    void tenantUsesItsEnabledRule() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        when(repository.findByRuleCode(TENANT, CODE)).thenReturn(tenantRule(1, "TS"));

        SysCodeRule effective = service.getEffectiveRule(TENANT, CODE);

        assertTrue(effective.isTenantRule());
        assertEquals("TS", effective.getSegments().getFirst().value());
        assertEquals(32, effective.getMaxLength());
    }

    @Test
    void tenantFallsBackWhenItsRuleIsDisabledOrMissing() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        when(repository.findByRuleCode(TENANT, CODE)).thenReturn(tenantRule(0, "TS"));

        assertFalse(service.getEffectiveRule(TENANT, CODE).isTenantRule());

        when(repository.findByRuleCode(TENANT, CODE)).thenReturn(null);

        assertFalse(service.getEffectiveRule(TENANT, CODE).isTenantRule());
    }

    @Test
    void disabledPlatformRuleFailsEvenWithAnEnabledTenantRule() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(0));
        when(repository.findByRuleCode(TENANT, CODE)).thenReturn(tenantRule(1, "TS"));

        BizException ex = assertThrows(BizException.class, () -> service.getEffectiveRule(TENANT, CODE));

        assertEquals("code.rule.disabled", ex.getMessageKey());
    }

    @Test
    void missingPlatformRuleFails() {
        BizException ex = assertThrows(BizException.class, () -> service.getEffectiveRule(TENANT, CODE));

        assertEquals("code.rule.not-found", ex.getMessageKey());
    }

    @Test
    void incompatibleTenantRuleFailsAtTakeTime() {
        SysCodeRule tenant = tenantRule(1, "T");
        SysCodeRule tooLong = SysCodeRuleBuilder.rule().text("X".repeat(40)).sequence(4).resetCycle(CodeResetCycle.DAY)
            .build();
        tenant.setSegments(tooLong.getSegments());
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        when(repository.findByRuleCode(TENANT, CODE)).thenReturn(tenant);

        BizException ex = assertThrows(BizException.class, () -> service.getEffectiveRule(TENANT, CODE));

        assertEquals("code.rule.incompatible", ex.getMessageKey());
    }

    @Test
    void copiesThePlatformConfigWhenNoConfigIsGiven() {
        SysCodeRule platform = platformRule(1);
        when(repository.findByRuleCode(null, CODE)).thenReturn(platform);

        service.createTenantRule(TENANT, new SysCodeTenantRuleCreateDTO(CODE, null));

        var saved = forClass(SysCodeRule.class);
        verify(repository).save(saved.capture());
        SysCodeRule entity = saved.getValue();
        assertEquals(TENANT, entity.getTenantId());
        assertEquals(platform.getSegments(), entity.getSegments());
        assertEquals(platform.getResetCycle(), entity.getResetCycle());
        assertNull(entity.getRuleName());
        assertNull(entity.getMaxLength());
            }

    @Test
    void rejectsADuplicateTenantRule() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        when(repository.findByRuleCode(TENANT, CODE)).thenReturn(tenantRule(1, "TS"));

        BizException ex = assertThrows(BizException.class,
            () -> service.createTenantRule(TENANT, new SysCodeTenantRuleCreateDTO(CODE, null)));

        assertEquals("code.rule.code.duplicate", ex.getMessageKey());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsATenantRuleThatUsesAnUndeclaredVariable() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        SysCodeRuleConfigDTO config = config(List.of(
            new SysCodeRuleConfigDTO.Segment("VARIABLE", null, null, null, null, null, null, "unknown", null, null),
            sequenceSegment()));

        BizException ex = assertThrows(BizException.class,
            () -> service.createTenantRule(TENANT, new SysCodeTenantRuleCreateDTO(CODE, config)));

        assertEquals("code.rule.variable.unknown", ex.getMessageKey());
        verify(repository, never()).save(any());
    }

    @Test
    void removingAPlatformRuleRemovesTheTenantRulesToo() {
        when(repository.findById(null, 10L)).thenReturn(platformRule(1));
        when(repository.removeByIdAndVersion(null, 10L, 0)).thenReturn(true);

        service.removeRule(10L, 0);

        verify(repository).removeByIdAndVersion(null, 10L, 0);
        verify(repository).removeAllTenantRules(CODE);
    }

    @Test
    void removingAMissingTenantRuleFails() {
        BizException ex = assertThrows(BizException.class, () -> service.removeTenantRule(TENANT, 20L, 0));

        assertEquals("code.rule.not-found", ex.getMessageKey());
        verify(repository, never()).removeByIdAndVersion(any(), any(), any());
    }

    @Test
    void updatingAPlatformRuleByIdChecksVersion() {
        when(repository.findById(null, 10L)).thenReturn(platformRule(1));
        when(repository.update(any())).thenReturn(true);
        SysCodeRuleUpdateDTO dto = new SysCodeRuleUpdateDTO(10L, "销售订单", 32, List.of(),
            config(List.of(sequenceSegment())), 0);

        UserContextHolder.runInPlatform(() -> service.updateRule(dto));

        verify(repository).update(any());

        SysCodeRuleUpdateDTO stale = new SysCodeRuleUpdateDTO(10L, "销售订单", 32, List.of(),
            config(List.of(sequenceSegment())), 1);
        assertThrows(BizException.class, () -> UserContextHolder.runInPlatform(() -> service.updateRule(stale)));
    }

    @Test
    void updatingATenantRuleByIdChecksBothVersions() {
        when(repository.findById(TENANT, 20L)).thenReturn(tenantRule(1, "TS"));
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        when(repository.update(any())).thenReturn(true);
        SysCodeTenantRuleUpdateDTO dto = new SysCodeTenantRuleUpdateDTO(20L,
            config(List.of(sequenceSegment())), 10L, 0, 0);

        service.updateTenantRule(TENANT, dto);

        verify(repository).update(any());

        SysCodeTenantRuleUpdateDTO stale = new SysCodeTenantRuleUpdateDTO(20L,
            config(List.of(sequenceSegment())), 10L, 0, 2);
        assertThrows(BizException.class, () -> service.updateTenantRule(TENANT, stale));
    }

    @Test
    void createsAValidPlatformRule() {
        SysCodeRuleCreateDTO dto = new SysCodeRuleCreateDTO("purchase.order", "采购订单", 32,
            List.of(new SysCodeVariableDTO(CodeVariables.BILL_TYPE, "单据类型")),
            config(List.of(new SysCodeRuleConfigDTO.Segment("TEXT", "PO", null, null, null, null, null, null, null, null),
                sequenceSegment())));

        service.createRule(dto);

        var saved = forClass(SysCodeRule.class);
        verify(repository).save(saved.capture());
        assertNull(saved.getValue().getTenantId());
        assertEquals("purchase.order", saved.getValue().getRuleCode());
        assertEquals(32, saved.getValue().getMaxLength());
        assertEquals(1, saved.getValue().getStatus());
    }

    @Test
    void rejectsAPlatformRuleCodeWithInvalidFormat() {
        SysCodeRuleCreateDTO dto = new SysCodeRuleCreateDTO("Bad Code", "x", 32, List.of(),
            config(List.of(sequenceSegment())));

        BizException ex = assertThrows(BizException.class, () -> service.createRule(dto));

        assertEquals("code.rule.rule-code.invalid", ex.getMessageKey());
        verify(repository, never()).save(any());
    }

    @Test
    void reportsOnlyTheFirstProblemOfAnInvalidPlatformRule() {
        SysCodeRuleCreateDTO dto = new SysCodeRuleCreateDTO("purchase.order", "x", 0, List.of(),
            config(List.of(new SysCodeRuleConfigDTO.Segment("TEXT", "PO", null, null, null, null, null, null, null, null))));

        BizException ex = assertThrows(BizException.class, () -> service.createRule(dto));

        assertEquals("code.rule.max-length.invalid", ex.getMessageKey());
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsAnUnknownEnumNameInTheRequest() {
        SysCodeRuleCreateDTO dto = new SysCodeRuleCreateDTO("purchase.order", "x", 32, List.of(),
            new SysCodeRuleConfigDTO(List.of(sequenceSegment()), "FOREVER", List.of(), "CURRENT_DATE", "EXPAND", 1));

        assertThrows(BizException.class, () -> service.createRule(dto));
        verify(repository, never()).save(any());
    }

    @Test
    void rejectsADuplicatePlatformRuleCode() {
        when(repository.findByRuleCode(null, "purchase.order")).thenReturn(platformRule(1));
        SysCodeRuleCreateDTO dto = new SysCodeRuleCreateDTO("purchase.order", "采购订单", 32, List.of(),
            config(List.of(sequenceSegment())));

        BizException ex = assertThrows(BizException.class, () -> service.createRule(dto));

        assertEquals("code.rule.code.duplicate", ex.getMessageKey());
    }

    @Test
    void convertsAConcurrentDuplicateInsertToTheDuplicateError() {
        doThrow(new DuplicateKeyException("uk_sys_code_rule_code")).when(repository).save(any());
        SysCodeRuleCreateDTO dto = new SysCodeRuleCreateDTO("purchase.order", "采购订单", 32, List.of(),
            config(List.of(sequenceSegment())));

        BizException ex = assertThrows(BizException.class, () -> service.createRule(dto));

        assertEquals("code.rule.code.duplicate", ex.getMessageKey());
    }

    @Test
    void convertsAConcurrentDuplicateTenantRuleInsert() {
        when(repository.findByRuleCode(null, CODE)).thenReturn(platformRule(1));
        doThrow(new DuplicateKeyException("uk_sys_code_rule_code")).when(repository).save(any());

        BizException ex = assertThrows(BizException.class,
            () -> service.createTenantRule(TENANT, new SysCodeTenantRuleCreateDTO(CODE, null)));

        assertEquals("code.rule.code.duplicate", ex.getMessageKey());
    }

    @Test
    void listsTheBuiltInVariablesWithI18nKeysAndDisplayNames() {
        initI18n();
        LocaleContextHolder.setLocale(Locale.US);
        List<SysCodeVariableVO> variables;
        try {
            variables = service.listBuiltInVariables();
        } finally {
            LocaleContextHolder.resetLocaleContext();
        }

        assertEquals(List.of(CodeVariables.ORG_CODE, CodeVariables.DEPT_CODE, CodeVariables.TENANT_CODE), variables.stream().map(SysCodeVariableVO::code).toList());
        assertEquals("code.var.built-in.orgCode", variables.getFirst().name());
        assertEquals("Organization code", variables.getFirst().displayName());
        assertTrue(variables.stream().allMatch(SysCodeVariableVO::builtIn));
    }

    @Test
    void previewShowsMissingVariablesAsPlaceholders() {
        initI18n();
        SysCodeRulePreviewDTO dto = new SysCodeRulePreviewDTO("purchase.order", 32,
            List.of(new SysCodeVariableDTO(CodeVariables.BILL_TYPE, "单据类型")),
            config(List.of(new SysCodeRuleConfigDTO.Segment("TEXT", "PO", null, null, null, null, null, null, null, null),
                new SysCodeRuleConfigDTO.Segment("VARIABLE", null, null, null, null, null, null, CodeVariables.BILL_TYPE,
                    null, null),
                new SysCodeRuleConfigDTO.Segment("TEXT", "-", null, null, null, null, null, null, null, null),
                sequenceSegment())));

        SysCodeRulePreviewVO preview = service.previewRule(dto);

        assertTrue(preview.valid(), preview.errorMessage());
        assertEquals("PO{%s}-0001".formatted(CodeVariables.BILL_TYPE), preview.code());
        assertNull(preview.message());
    }

    @Test
    void previewReportsTheFirstProblemOfAnInvalidRule() {
        initI18n();
        SysCodeRulePreviewDTO dto = new SysCodeRulePreviewDTO("purchase.order", 32, List.of(),
            config(List.of(new SysCodeRuleConfigDTO.Segment("TEXT", "PO", null, null, null, null, null, null, null, null))));

        SysCodeRulePreviewVO preview = service.previewRule(dto);

        assertFalse(preview.valid());
        assertNull(preview.code());
        assertTrue(StringUtils.isNotEmpty(preview.errorMessage()));
    }

    private void initI18n() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
    }

    private SysCodeRuleConfigDTO config(List<SysCodeRuleConfigDTO.Segment> segments) {
        return new SysCodeRuleConfigDTO(segments, "NONE", List.of(), "CURRENT_DATE", "EXPAND", 1);
    }

    private SysCodeRuleConfigDTO.Segment sequenceSegment() {
        return new SysCodeRuleConfigDTO.Segment("SEQUENCE", null, null, 4, 1L, 1L, true, null, null, null);
    }

    private SysCodeRule platformRule(int status) {
        SysCodeRule rule = SysCodeRuleBuilder.rule().ruleCode(CODE).text("SO").date(CodeDateFormat.YYYYMMDD).sequence(4)
            .resetCycle(CodeResetCycle.DAY).status(status).build();
        rule.setId(10L);
        rule.setVersion(0);
        return rule;
    }

    private SysCodeRule tenantRule(int status, String prefix) {
        SysCodeRule rule = SysCodeRuleBuilder.rule().ruleCode(CODE).tenantId(TENANT).text(prefix)
            .date(CodeDateFormat.YYYYMMDD).sequence(4).resetCycle(CodeResetCycle.DAY).status(status).build();
        rule.setId(20L);
        rule.setVersion(0);
        return rule;
    }
}
