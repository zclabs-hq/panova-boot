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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageTemplateOptionDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageTemplateAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateContentDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateCreateDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplatePreviewDTO;
import cn.zclabs.panova.modules.system.application.dto.message.SysMessageTemplateUpdateDTO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplatePreviewVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageTemplateVO;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageScene;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageTemplate;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneConfig;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageChannelRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageSceneRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageTemplateRepository;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageSceneChannel;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageTemplateContent;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageHtmlSanitizer;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateGuard;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageTemplateRenderer;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageVariableFormatter;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.StaticMessageSource;

import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 独立模板的场景关联、预置内容、共用变量，以及创建、修改、删除、发送、迁移和预览
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-12
 */
@ExtendWith(MockitoExtension.class)
class SysMessageTemplateServiceTest {

    /** 租户工作区 */
    private static final Long TENANT = 7L;
    /** 租户自己的模板编码 */
    private static final String BRIEF = "order.brief";
    /** 测试场景，预置模板编码与场景编码相同 */
    private static final MessageSceneDefinition ORDER = MessageSceneDefinition.builder("test.order.approved")
        .nameKey("test.order").category(MessageCategory.BUSINESS)
        .variable("orderNo", MessageVariableType.STRING, 32, "SO20261010001")
        .variable("code", MessageVariableType.STRING, 6, "123456")
        .action("SalesOrder", "orderId")
        .defaultChannels(MessageChannel.IN_APP)
        .build();
    /** 与订单场景共用 orderNo、没有 code 的场景 */
    private static final MessageSceneDefinition SHIPPED = MessageSceneDefinition.builder("test.order.shipped")
        .nameKey("test.shipped").category(MessageCategory.BUSINESS)
        .variable("orderNo", MessageVariableType.STRING, 32, "SO20261010001")
        .defaultChannels(MessageChannel.IN_APP)
        .build();

    /** 验证码安全场景，预置模板编码与场景编码相同 */
    private static final MessageSceneDefinition SECURITY_VERIFY = MessageSceneDefinition.builder("test.auth.verify-code")
        .nameKey("test.verify").category(MessageCategory.SECURITY)
        .variable("code", MessageVariableType.STRING, 6, "123456")
        .defaultChannels(MessageChannel.EMAIL)
        .build();

    @Mock
    private SysMessageTemplateRepository sysMessageTemplateRepository;
    @Mock
    private SysMessageSceneRepository sysMessageSceneRepository;
    @Mock
    private SysMessageChannelRepository sysMessageChannelRepository;
    @Mock
    private SysMessageSceneService sysMessageSceneService;
    @Mock
    private SysSettingValueService sysSettingValueService;

    /** i18n 资源，未登记的键按原键返回 */
    private final StaticMessageSource messageSource = new StaticMessageSource();

    /** 订单场景的预置模板，迁移脚本写入平台 */
    private SysMessageTemplate preset;

    /** 被测用例 */
    private SysMessageTemplateService service;

    @BeforeEach
    void setUp() {
        messageSource.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messageSource);
        WorkspaceTestSupport.enter(TENANT);
        MessageTemplateGuard guard = new MessageTemplateGuard(messageSource);
        service = new SysMessageTemplateService(
            new MessageSceneRegistry(List.of(() -> List.of(ORDER, SHIPPED, SECURITY_VERIFY)), List.of()),
            mock(OperationLogRecorder.class, RETURNS_MOCKS), sysMessageChannelRepository, sysMessageSceneRepository,
            sysMessageTemplateRepository, sysMessageSceneService, sysSettingValueService, guard,
            new MessageHtmlSanitizer(guard),
            messageSource,
            new MessageTemplateRenderer(messageSource, new MessageVariableFormatter(messageSource)),
            new SysMessageTemplateAssemblerImpl());
        preset = template(1L, null, ORDER.code(), "默认");
        lenient().when(sysSettingValueService.getMessageSetting(TENANT)).thenReturn(MessageSetting.defaultSetting());
        lenient().when(sysMessageTemplateRepository.findByCode(null, ORDER.code())).thenReturn(preset);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void listShowsTheScenesLinkedInTheWorkspaceAndWhichOneUsesItAsDefault() {
        when(sysMessageTemplateRepository.findAllVisible(TENANT)).thenReturn(List.of(template(11L, TENANT, BRIEF, "租户")));
        when(sysMessageSceneService.listConfigs()).thenReturn(List.of(
            new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null),
            new MessageSceneConfig(SHIPPED, TENANT, scene(SHIPPED, List.of(BRIEF), null), null)));

        SysMessageTemplateVO vo = service.listTemplates().getFirst();

        assertEquals(BRIEF, vo.code());
        assertFalse(vo.preset());
        assertEquals(List.of(ORDER.code(), SHIPPED.code()), vo.scenes().stream().map(SysMessageTemplateVO.Scene::sceneCode).toList());
        assertTrue(vo.scenes().get(0).defaultTemplate());
        assertFalse(vo.scenes().get(1).defaultTemplate());
        assertEquals(List.of(MessageChannel.IN_APP), vo.channels());
        assertNull(vo.contents());
    }

    @Test
    void presetListsItsSceneAndCoversChannelsOnlyWhileItIsTheDefault() {
        when(sysMessageTemplateRepository.findAllVisible(TENANT)).thenReturn(List.of(preset));
        when(sysMessageSceneService.listConfigs()).thenReturn(List.of(
            new MessageSceneConfig(SysNoticeMessageSceneProvider.MANUAL, TENANT, null, null),
            new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null),
            new MessageSceneConfig(SHIPPED, TENANT, null, null)));

        SysMessageTemplateVO vo = service.listTemplates().getFirst();

        // 租户查看平台的预置模板，只读；订单场景另选了默认模板，预置模板只在指定时使用
        assertTrue(vo.preset());
        assertTrue(vo.readonly());
        assertEquals(List.of(ORDER.code()), vo.scenes().stream().map(SysMessageTemplateVO.Scene::sceneCode).toList());
        assertFalse(vo.scenes().getFirst().defaultTemplate());
        assertEquals(List.of(), vo.channels());

        when(sysMessageSceneService.listConfigs()).thenReturn(List.of(
            new MessageSceneConfig(ORDER, TENANT, null, null)));
        SysMessageTemplateVO asDefault = service.listTemplates().getFirst();
        assertTrue(asDefault.scenes().getFirst().defaultTemplate());
        assertEquals(List.of(MessageChannel.IN_APP), asDefault.channels());
    }

    @Test
    void draftStartsFromTheChosenTemplateOrTheSceneDefault() {
        when(sysMessageSceneService.getConfig(ORDER))
            .thenReturn(new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null));
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of(BRIEF)))
            .thenReturn(List.of(template(11L, TENANT, BRIEF, "租户")));

        SysMessageTemplateVO draft = service.getTemplateDraft(ORDER.code(), null);
        assertEquals("租户", draft.contents().get(MessageChannel.IN_APP).get("zh-CN").title());
        assertNull(draft.code());
        assertEquals("默认", service.getTemplateDraft(ORDER.code(), ORDER.code())
            .contents().get(MessageChannel.IN_APP).get("zh-CN").title());
        BizException ex = assertThrows(BizException.class, () -> service.getTemplateDraft(ORDER.code(), "other"));
        assertEquals("message.template.unavailable", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).findVisibleByCodes(TENANT, List.of("other"));
    }

    @Test
    void editingOffersOnlyTheVariablesSharedByAllLinkedScenes() {
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(template(11L, TENANT, BRIEF, "租户"));
        when(sysMessageSceneRepository.findByTemplateCode(TENANT, BRIEF)).thenReturn(List.of(
            scene(ORDER, List.of(BRIEF), BRIEF), scene(SHIPPED, List.of(BRIEF), BRIEF)));

        List<String> declared = service.getTemplate(11L).variables().stream().filter(variable -> !variable.builtIn())
            .map(SysMessageTemplateVO.Variable::name).toList();

        assertEquals(List.of("orderNo"), declared);
    }

    @Test
    void presetOffersTheVariablesOfTheScenesReferencingIt() {
        when(sysMessageTemplateRepository.findById(1L)).thenReturn(preset);

        List<String> declared = service.getTemplate(1L).variables().stream().filter(variable -> !variable.builtIn())
            .map(SysMessageTemplateVO.Variable::name).toList();

        assertEquals(List.of("orderNo", "code"), declared);
    }

    @Test
    void savingAVariableOneLinkedSceneLacksIsRejected() {
        SysMessageTemplate existing = template(11L, TENANT, BRIEF, "租户");
        existing.setVersion(1);
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(existing);
        when(sysMessageSceneRepository.findByTemplateCode(TENANT, BRIEF)).thenReturn(List.of(
            scene(ORDER, List.of(BRIEF), BRIEF), scene(SHIPPED, List.of(BRIEF), BRIEF)));

        BizException ex = assertThrows(BizException.class, () -> service.updateTemplate(11L,
            update("租户", content("验证码 {{code}}", "订单 {{orderNo}}"), 1)));

        assertEquals("message.template.field.error", ex.getMessageKey());
        assertEquals("message.template.variable.undeclared", ((BizException) ex.getCause()).getMessageKey());
        verify(sysMessageTemplateRepository, never()).update(any());
    }

    @Test
    void savingChecksEveryConfigUsingTheTemplateBeforeUpdating() {
        SysMessageTemplate existing = template(11L, TENANT, BRIEF, "租户");
        existing.setVersion(1);
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(existing);
        when(sysMessageSceneRepository.findByTemplateCode(TENANT, BRIEF))
            .thenReturn(List.of(scene(ORDER, List.of(BRIEF), BRIEF)));
        when(sysMessageTemplateRepository.update(existing)).thenReturn(true);

        service.updateTemplate(11L, update("改名", content("订单 {{orderNo}}", "已审核"), 1));

        InOrder order = inOrder(sysMessageSceneService, sysMessageTemplateRepository);
        order.verify(sysMessageSceneService).checkTemplateUsages(existing);
        order.verify(sysMessageTemplateRepository).update(existing);
        assertEquals("改名", existing.getName());
        assertEquals(BRIEF, existing.getCode());
    }

    @Test
    void presetKeepsItsNameKeyWhenNotRenamed() {
        WorkspaceTestSupport.enter(null);
        messageSource.addMessage("message.scene.test.order", LocaleContextHolder.getLocale(), "订单审核通过");
        preset.setName("message.scene.test.order");
        preset.setVersion(1);
        when(sysMessageTemplateRepository.findById(1L)).thenReturn(preset);
        when(sysMessageTemplateRepository.update(preset)).thenReturn(true);

        assertEquals("订单审核通过", service.getTemplate(1L).name());
        service.updateTemplate(1L, update("订单审核通过", content("订单 {{orderNo}}", "已审核"), 1));
        assertEquals("message.scene.test.order", preset.getName());

        service.updateTemplate(1L, update("审核通知", content("订单 {{orderNo}}", "已审核"), 1));
        assertEquals("审核通知", preset.getName());
    }

    @Test
    void staleVersionIsRejected() {
        SysMessageTemplate existing = template(11L, TENANT, BRIEF, "租户");
        existing.setVersion(3);
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(existing);

        BizException ex = assertThrows(BizException.class,
            () -> service.updateTemplate(11L, update("租户", content("订单", "已审核"), 2)));

        assertEquals(ResultCode.CONCURRENT_UPDATE, ex.getResultCode());
    }

    @Test
    void tenantCanReadButNotChangeAPlatformTemplate() {
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(template(11L, null, "order.platform", "平台"));

        assertTrue(service.getTemplate(11L).readonly());
        BizException ex = assertThrows(BizException.class,
            () -> service.updateTemplate(11L, update("平台", content("订单", "已审核"), 0)));

        assertEquals("message.template.readonly", ex.getMessageKey());
    }

    @Test
    void templateOfAnotherTenantIsNotFound() {
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(template(11L, 8L, BRIEF, "别家"));

        BizException ex = assertThrows(BizException.class, () -> service.getTemplate(11L));

        assertEquals("message.template.not-found", ex.getMessageKey());
    }

    @Test
    void duplicateNameIsRejectedBeforeSaving() {
        when(sysMessageTemplateRepository.existsByName(TENANT, "订单通知", null)).thenReturn(true);

        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(create(BRIEF)));

        assertEquals("message.template.name.duplicate", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).save(any());
    }

    @Test
    void duplicateCodeIsRejectedBeforeSaving() {
        when(sysMessageTemplateRepository.existsByCode(TENANT, BRIEF)).thenReturn(true);

        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(create(BRIEF)));

        assertEquals("message.template.code.duplicate", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).save(any());
    }

    @Test
    void tenantCannotReuseAPlatformCode() {
        // 本工作区没有这个编码，平台已有
        when(sysMessageTemplateRepository.existsByCode(TENANT, ORDER.code())).thenReturn(false);
        when(sysMessageTemplateRepository.existsByCode(null, ORDER.code())).thenReturn(true);

        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(create(ORDER.code())));

        assertEquals("message.template.code.platform-duplicate", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).save(any());
    }

    @Test
    void newTemplateIsSavedAndThenLinkedToItsScene() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sys:message-scene:update")).thenReturn(true);
            doAnswer(invocation -> {
                invocation.<SysMessageTemplate>getArgument(0).setId(21L);
                return null;
            }).when(sysMessageTemplateRepository).save(any());

            Long id = service.createTemplate(create(BRIEF));

            assertEquals(21L, id);
            InOrder order = inOrder(sysMessageTemplateRepository, sysMessageSceneService);
            order.verify(sysMessageTemplateRepository).save(any());
            order.verify(sysMessageSceneService).linkTemplate(any(), any());
            verify(sysMessageSceneService).linkTemplate(any(),
                argThat(template -> BRIEF.equals(template.getCode()) && TENANT.equals(template.getTenantId())));
        }
    }

    @Test
    void newTemplateIsNotLinkedWithoutSceneUpdatePermission() {
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.hasPermission("sys:message-scene:update")).thenReturn(false);
            doAnswer(invocation -> {
                invocation.<SysMessageTemplate>getArgument(0).setId(21L);
                return null;
            }).when(sysMessageTemplateRepository).save(any());

            Long id = service.createTemplate(create(BRIEF));

            assertEquals(21L, id);
            verify(sysMessageTemplateRepository).save(any());
            verify(sysMessageSceneService, never()).linkTemplate(any(), any());
        }
    }

    @Test
    void platformTemplateCannotReuseATenantCode() {
        WorkspaceTestSupport.enter(null);
        // 平台尚无这个编码，任一租户已占用时仍拒绝创建
        when(sysMessageTemplateRepository.existsByCode(null, BRIEF)).thenReturn(false);
        when(sysMessageTemplateRepository.existsTenantByCode(BRIEF)).thenReturn(true);

        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(create(BRIEF)));

        assertEquals("message.template.code.tenant-duplicate", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).save(any());
    }

    @Test
    void presetLosingASecurityVariableIsRejected() {
        WorkspaceTestSupport.enter(null);
        // 验证码场景的预置模板须保留用于显示验证码的 code 变量
        SysMessageTemplate presetForSecurity = template(2L, null, SECURITY_VERIFY.code(), "验证码");
        presetForSecurity.setVersion(1);
        when(sysMessageTemplateRepository.findById(2L)).thenReturn(presetForSecurity);

        BizException ex = assertThrows(BizException.class, () -> service.updateTemplate(2L,
            update("验证码", content("验证码通知", "您的验证码已发送"), 1)));

        assertEquals("message.template.preset.variable-missing", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).update(any());
    }

    @Test
    void presetKeepingSecurityVariablesUpdates() {
        WorkspaceTestSupport.enter(null);
        SysMessageTemplate presetForSecurity = template(2L, null, SECURITY_VERIFY.code(), "验证码");
        presetForSecurity.getContents().values().forEach(byLocale ->
            byLocale.compute("zh-CN", (k, v) -> MessageTemplateContent.of("验证码", "验证码 {{code}}")));
        presetForSecurity.setVersion(1);
        when(sysMessageTemplateRepository.findById(2L)).thenReturn(presetForSecurity);
        when(sysMessageTemplateRepository.update(presetForSecurity)).thenReturn(true);

        service.updateTemplate(2L, update("验证码", content("验证码", "验证码 {{code}}"), 1));

        verify(sysMessageTemplateRepository).update(presetForSecurity);
    }

    @Test
    void newTemplateUsingAnUndeclaredVariableIsRejected() {
        SysMessageTemplateCreateDTO dto = new SysMessageTemplateCreateDTO(SHIPPED.code(), "shipped.brief", "发货通知",
            List.of("zh-CN"), "zh-CN", Map.of(MessageChannel.IN_APP, Map.of("zh-CN", content("验证码 {{code}}", "已发货"))),
            null, null);

        BizException ex = assertThrows(BizException.class, () -> service.createTemplate(dto));

        assertEquals("message.template.field.error", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).save(any());
    }

    @Test
    void linkedTemplateCannotBeDeleted() {
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(template(11L, TENANT, BRIEF, "租户"));
        when(sysMessageSceneRepository.findByTemplateCode(TENANT, BRIEF))
            .thenReturn(List.of(scene(ORDER, List.of(BRIEF), null)));

        BizException ex = assertThrows(BizException.class, () -> service.removeTemplate(11L, 0));

        assertEquals("message.template.referenced", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).remove(anyLong(), anyInt());
    }

    @Test
    void presetCannotBeDeleted() {
        WorkspaceTestSupport.enter(null);
        when(sysMessageTemplateRepository.findById(1L)).thenReturn(preset);

        BizException ex = assertThrows(BizException.class, () -> service.removeTemplate(1L, 0));

        assertEquals("message.template.preset-referenced", ex.getMessageKey());
        verify(sysMessageTemplateRepository, never()).remove(anyLong(), anyInt());
    }

    @Test
    void unlinkedTemplateIsDeletedWithItsVersion() {
        SysMessageTemplate existing = template(11L, TENANT, BRIEF, "租户");
        existing.setVersion(2);
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(existing);
        when(sysMessageTemplateRepository.remove(11L, 2)).thenReturn(true);

        service.removeTemplate(11L, 2);

        verify(sysMessageTemplateRepository).remove(11L, 2);
    }

    @Test
    void sendUsesTheSpecifiedTemplateWhenTheSceneLinksIt() {
        SysMessageTemplate linked = template(12L, TENANT, "order.short", "简洁版");
        MessageSceneConfig config = new MessageSceneConfig(ORDER, TENANT,
            scene(ORDER, List.of(BRIEF, "order.short"), BRIEF), null);
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of("order.short"))).thenReturn(List.of(linked));

        assertSame(linked, service.sendTemplateFor(config, "order.short"));
    }

    @Test
    void sendFallsBackToTheDefaultWhenTheTemplateIsNoLongerLinked() {
        SysMessageTemplate fallback = template(11L, TENANT, BRIEF, "默认");
        MessageSceneConfig config = new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null);
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of(BRIEF))).thenReturn(List.of(fallback));

        assertSame(fallback, service.sendTemplateFor(config, "gone"));
        verify(sysMessageTemplateRepository, never()).findVisibleByCodes(TENANT, List.of("gone"));
    }

    @Test
    void presetCodeAlwaysUsesThePlatformPreset() {
        MessageSceneConfig config = new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null);

        assertSame(preset, service.sendTemplateFor(config, ORDER.code()));
        verify(sysMessageTemplateRepository, never()).findVisibleByCodes(TENANT, List.of(ORDER.code()));
    }

    @Test
    void extraPresetIsAvailableWithoutLinkAndReadFromThePlatform() {
        // 额外的预置模板不需要关联，也不受租户默认模板影响，始终取平台的模板
        String urge = ORDER.code() + ".urge";
        MessageSceneDefinition withExtra = MessageSceneDefinition.builder(ORDER.code()).nameKey("test.order")
            .category(MessageCategory.BUSINESS)
            .variable("orderNo", MessageVariableType.STRING, 32, "SO20261010001")
            .defaultChannels(MessageChannel.IN_APP)
            .extraPresetTemplates(urge)
            .build();
        SysMessageTemplate extra = template(2L, null, urge, "催办");
        when(sysMessageTemplateRepository.findByCode(null, urge)).thenReturn(extra);
        MessageSceneConfig config = new MessageSceneConfig(withExtra, TENANT,
            scene(withExtra, List.of(BRIEF), BRIEF), null);

        assertSame(extra, service.sendTemplateFor(config, urge));
        verify(sysMessageTemplateRepository, never()).findVisibleByCodes(TENANT, List.of(urge));
    }

    @Test
    void deletedLinkedTemplateFallsBackToThePreset() {
        MessageSceneConfig config = new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null);

        assertSame(preset, service.sendTemplateFor(config, null));
    }

    @Test
    void migratedOverridesStillDecideTheTemplateInUse() {
        // 租户覆盖迁移为租户自己的模板，关联到租户场景配置并设为默认，仍然优先
        String tenantCode = ORDER.code() + ".tenant";
        SysMessageTemplate tenantOverride = template(11L, TENANT, tenantCode, "租户");
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of(tenantCode)))
            .thenReturn(List.of(tenantOverride));
        MessageSceneConfig config = new MessageSceneConfig(ORDER, TENANT,
            scene(ORDER, List.of(tenantCode), tenantCode), null);
        assertSame(tenantOverride, service.sendTemplateFor(config, null));

        // 平台覆盖迁移后就是预置模板；租户没有覆盖时，不论有没有场景配置都使用它
        config = new MessageSceneConfig(ORDER, TENANT, scene(ORDER, null, null), null);
        assertSame(preset, service.sendTemplateFor(config, null));
        config = new MessageSceneConfig(ORDER, TENANT, null, null);
        assertSame(preset, service.sendTemplateFor(config, null));
    }

    @Test
    void availableTemplatesListThePresetFirst() {
        when(sysMessageSceneService.getConfig(ORDER))
            .thenReturn(new MessageSceneConfig(ORDER, TENANT, scene(ORDER, List.of(BRIEF), BRIEF), null));
        when(sysMessageTemplateRepository.findVisibleByCodes(TENANT, List.of(BRIEF)))
            .thenReturn(List.of(template(11L, TENANT, BRIEF, "租户")));

        List<MessageTemplateOptionDTO> options = service.listSceneTemplateOptions(ORDER.code());

        assertEquals(List.of(ORDER.code(), BRIEF), options.stream().map(MessageTemplateOptionDTO::code).toList());
        assertFalse(options.get(0).defaultTemplate());
        assertTrue(options.get(1).defaultTemplate());
    }

    @Test
    void testSendRequiresATemplateTheSceneCanUse() {
        when(sysMessageSceneService.getConfig(ORDER)).thenReturn(new MessageSceneConfig(ORDER, TENANT, null, null));
        when(sysMessageTemplateRepository.findById(11L)).thenReturn(template(11L, TENANT, BRIEF, "租户"));
        when(sysMessageTemplateRepository.findById(1L)).thenReturn(preset);

        BizException ex = assertThrows(BizException.class, () -> service.getTestTemplateCode(ORDER, 11L));

        assertEquals("message.template.unavailable", ex.getMessageKey());
        assertEquals(ORDER.code(), service.getTestTemplateCode(ORDER, 1L));
    }

    @Test
    void previewCountsSmsSegments() {
        SysMessageTemplatePreviewVO preview = service.previewTemplate(new SysMessageTemplatePreviewDTO(null,
            ORDER.code(), MessageChannel.SMS, "zh-CN", null, null, "订单{{orderNo}}，验证码{{code}}"));

        assertEquals("订单SO20261010001，验证码123456", preview.preview());
        assertEquals(25, preview.length());
        assertEquals(1, preview.segments());
    }

    @Test
    void emailPreviewSanitizesTheBodyAndWrapsItInTheLayout() {
        SysMessageTemplatePreviewVO preview = service.previewTemplate(new SysMessageTemplatePreviewDTO(null,
            ORDER.code(), MessageChannel.EMAIL, "zh-CN", "订单 {{orderNo}}", "<p>{{orderNo}}</p><script>x</script>",
            null));

        assertEquals("订单 SO20261010001", preview.title());
        assertTrue(preview.body().startsWith("<!DOCTYPE html>"));
        assertTrue(preview.body().contains("<p>SO20261010001</p>"));
        assertFalse(preview.body().contains("<script>"));
    }

    private static SysMessageTemplateContentDTO content(String title, String body) {
        return new SysMessageTemplateContentDTO(title, body, null, null, null, null, null);
    }

    private static SysMessageTemplateCreateDTO create(String code) {
        return new SysMessageTemplateCreateDTO(ORDER.code(), code, "订单通知", List.of("zh-CN"), "zh-CN",
            Map.of(MessageChannel.IN_APP, Map.of("zh-CN", content("订单 {{orderNo}}", "已审核"))), null, null);
    }

    private static SysMessageTemplateUpdateDTO update(String name, SysMessageTemplateContentDTO inApp,
                                                      Integer version) {
        return new SysMessageTemplateUpdateDTO(name, List.of("zh-CN"), "zh-CN",
            Map.of(MessageChannel.IN_APP, Map.of("zh-CN", inApp)), null, null, version);
    }

    private static SysMessageScene scene(MessageSceneDefinition definition, List<String> templateCodes,
                                         String defaultTemplateCode) {
        SysMessageScene scene = new SysMessageScene();
        scene.setTenantId(TENANT);
        scene.setSceneCode(definition.code());
        scene.setName(definition.code());
        scene.setStatus(1);
        scene.setChannels(List.of(new MessageSceneChannel(MessageChannel.IN_APP, null)));
        scene.setTemplateCodes(templateCodes);
        scene.setDefaultTemplateCode(defaultTemplateCode);
        return scene;
    }

    private static SysMessageTemplate template(Long id, Long tenantId, String code, String title) {
        SysMessageTemplate template = new SysMessageTemplate();
        template.setId(id);
        template.setTenantId(tenantId);
        template.setCode(code);
        template.setName(title);
        template.setLocales(List.of("zh-CN"));
        template.setDefaultLocale("zh-CN");
        Map<MessageChannel, Map<String, MessageTemplateContent>> contents = new EnumMap<>(MessageChannel.class);
        contents.put(MessageChannel.IN_APP,
            new LinkedHashMap<>(Map.of("zh-CN", MessageTemplateContent.of(title, "订单 {{orderNo}} 已审核"))));
        template.setContents(contents);
        return template;
    }
}
