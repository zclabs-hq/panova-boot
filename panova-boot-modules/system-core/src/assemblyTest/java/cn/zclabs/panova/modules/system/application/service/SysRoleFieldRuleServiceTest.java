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

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.OperationType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.log.OperationLogTestSupport;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.dto.role.SysRoleFieldRuleAssignDTO;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.controller.vo.role.SysFieldResourceVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.plugins.log.storage.api.dto.OperationLogEventDTO;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InOrder;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 角色字段权限规则应用服务测试：资源翻译、规则校验、默认权限的保存规则和操作日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@ExtendWith(MockitoExtension.class)
class SysRoleFieldRuleServiceTest {

    /**
     * 测试资源编码，保证在 modules 扫描范围内全局唯一
     */
    private static final String RESOURCE_CODE = "test.role-field-rule";

    @Mock
    private FieldPermissionAuthorizer authorizer;

    @Mock
    private SysRoleFieldRuleRepository repository;

    @Mock
    private SysRoleService sysRoleService;

    @Mock
    private RoleAssignGuard roleAssignGuard;

    @Mock
    private SysCustomFieldDefRepository customFieldDefRepository;

    /**
     * 操作日志分发器替身
     */
    private LogDispatcher logDispatcher;

    /**
     * 字段权限动态目录
     */
    private FieldPermissionCatalog catalog;

    /**
     * 捕获保存的字段权限规则列表
     */
    @Captor
    private ArgumentCaptor<List<SysRoleFieldRule>> rulesCaptor;

    /**
     * 被测应用服务
     */
    private SysRoleFieldRuleService service;

    @BeforeEach
    void setUp() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        LocaleContextHolder.setLocale(Locale.SIMPLIFIED_CHINESE);
        logDispatcher = mock(LogDispatcher.class);
        OperationLogRecorder recorder = OperationLogTestSupport.recorder(logDispatcher);
        FieldPermissionRegistry registry = new FieldPermissionRegistry(List.of(FixtureResourceVO.class));
        CustomFieldEntityRegistry entityRegistry = new CustomFieldEntityRegistry(List.of(
            new cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider() {
                @Override
                public String entityCode() {
                    return RESOURCE_CODE;
                }

                @Override
                public String labelKey() {
                    return "data-resource.sales.order";
                }

                @Override
                public String tableKey() {
                    return "workspace.test.role-field-rule";
                }
            }));
        catalog = new FieldPermissionCatalog(registry, entityRegistry, customFieldDefRepository);
        lenient().when(customFieldDefRepository.findControlledEnabledByEntityCodes(any())).thenReturn(List.of());
        SysRole role = new SysRole();
        role.setId(101L);
        role.setVersion(2);
        lenient().when(sysRoleService.isBuiltinAdminRole(anyLong())).thenReturn(false);
        lenient().when(sysRoleService.isBuiltinAdminRole(any(SysRole.class))).thenReturn(false);
        lenient().when(sysRoleService.requireCurrentContextRole(anyLong())).thenReturn(role);
        lenient().when(sysRoleService.incrementVersion(101L, 9L, 2)).thenReturn(true);
        lenient().when(authorizer.getResourceLevels(RESOURCE_CODE)).thenReturn(Map.of(
            "amount", FieldPermissionLevel.EDITABLE,
            "status", FieldPermissionLevel.READ_ONLY));
        service = new SysRoleFieldRuleService(catalog, recorder, repository, sysRoleService, authorizer, roleAssignGuard);
        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(1L)
            .account("tenantAdmin")
            .realName("租户管理员")
            .roleCodes(List.of(RoleCode.TENANT_ADMIN.getCode()))
            .timeZone(TimeZones.DEFAULT_ID)
            .build());
        WorkspaceTestSupport.enter(9L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        LocaleContextHolder.resetLocaleContext();
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void listResourcesTranslatesResourceAndFieldLabelsByCurrentLocale() {
        List<SysFieldResourceVO> zh = service.listResources();
        assertThat(zh).hasSize(1);
        assertThat(zh.getFirst().resourceCode()).isEqualTo(RESOURCE_CODE);
        assertThat(zh.getFirst().label()).isEqualTo("销售订单");
        assertThat(zh.getFirst().fields())
            .extracting(SysFieldResourceVO.Field::label)
            .containsExactly("金额", "状态");

        LocaleContextHolder.setLocale(Locale.US);
        List<SysFieldResourceVO> en = service.listResources();
        assertThat(en.getFirst().label()).isEqualTo("Sales orders");
        assertThat(en.getFirst().fields())
            .extracting(SysFieldResourceVO.Field::label)
            .containsExactly("Amount", "Status");
    }

    @Test
    void assignPersistsOnlyNonDefaultRulesIncrementsRoleVersionAndRecordsOperationLog() {
        SysRoleFieldRuleAssignDTO dto = new SysRoleFieldRuleAssignDTO();
        dto.setVersion(2);
        dto.setDefinitionVersions(Map.of());
        dto.setRules(List.of(
            item(RESOURCE_CODE, "amount", "READ_ONLY"),
            item(RESOURCE_CODE, "status", "READ_ONLY")));

        assertThat(service.assign(101L, dto)).isEqualTo(3);

        verify(roleAssignGuard).assertNotHeldRole(101L);
        InOrder order = inOrder(sysRoleService, repository);
        order.verify(sysRoleService).requireCurrentContextRole(101L);
        order.verify(repository).findByRoleId(101L);
        order.verify(sysRoleService).incrementVersion(101L, 9L, 2);
        order.verify(repository).saveAll(rulesCaptor.capture());
        assertThat(rulesCaptor.getValue())
            .extracting(SysRoleFieldRule::getFieldKey, SysRoleFieldRule::getPermissionLevel)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("amount", "READ_ONLY"));

        // 只读字段只有改为隐藏时才需要保存规则
        SysRole updatedRole = new SysRole();
        updatedRole.setId(101L);
        updatedRole.setVersion(3);
        when(sysRoleService.requireCurrentContextRole(101L)).thenReturn(updatedRole);
        when(sysRoleService.incrementVersion(101L, 9L, 3)).thenReturn(true);
        when(repository.findByRoleId(101L)).thenReturn(rulesCaptor.getValue());
        dto.setVersion(3);
        dto.setDefinitionVersions(Map.of());
        dto.setRules(List.of(
            item(RESOURCE_CODE, "amount", "READ_ONLY"),
            item(RESOURCE_CODE, "status", "HIDDEN")));
        assertThat(service.assign(101L, dto)).isEqualTo(4);
        verify(repository, org.mockito.Mockito.times(2)).saveAll(rulesCaptor.capture());
        assertThat(rulesCaptor.getValue())
            .extracting(SysRoleFieldRule::getFieldKey, SysRoleFieldRule::getPermissionLevel)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("status", "HIDDEN"));

        List<OperationLogEventDTO> events = OperationLogTestSupport.dispatched(logDispatcher);
        assertThat(events).hasSize(2).allSatisfy(event -> {
            assertThat(event.operationType()).isEqualTo(OperationType.UPDATE);
            assertThat(event.content()).isEqualTo("调整角色字段权限");
        });
    }

    @Test
    void assignValidatesVersionBeforeCheckingNoOp() {
        SysRoleFieldRuleAssignDTO missingVersion = new SysRoleFieldRuleAssignDTO();
        missingVersion.setDefinitionVersions(Map.of());
        missingVersion.setRules(List.of());
        assertThatThrownBy(() -> service.assign(101L, missingVersion))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.BAD_REQUEST));

        SysRoleFieldRuleAssignDTO stale = new SysRoleFieldRuleAssignDTO();
        stale.setVersion(1);
        stale.setDefinitionVersions(Map.of());
        stale.setRules(List.of());
        assertThatThrownBy(() -> service.assign(101L, stale))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        SysRoleFieldRuleAssignDTO unchanged = new SysRoleFieldRuleAssignDTO();
        unchanged.setVersion(2);
        unchanged.setDefinitionVersions(Map.of());
        unchanged.setRules(List.of());
        when(repository.findByRoleId(101L)).thenReturn(List.of());
        assertThat(service.assign(101L, unchanged)).isEqualTo(2);
        verify(sysRoleService, never()).incrementVersion(anyLong(), any(), anyInt());
    }

    @Test
    void assignIgnoresRuleOrderAndRejectsDuplicateBeforeInvalidLevel() {
        SysRoleFieldRuleAssignDTO dto = new SysRoleFieldRuleAssignDTO();
        dto.setVersion(2);
        dto.setDefinitionVersions(Map.of());
        dto.setRules(List.of(item(RESOURCE_CODE, "status", "HIDDEN"), item(RESOURCE_CODE, "amount", "READ_ONLY")));
        when(repository.findByRoleId(101L)).thenReturn(List.of(
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "amount", "READ_ONLY"),
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "status", "HIDDEN")));

        assertThat(service.assign(101L, dto)).isEqualTo(2);
        dto.setRules(List.of(item(RESOURCE_CODE, "amount", "EDITABLE"), item(RESOURCE_CODE, "amount", "UNKNOWN")));
        assertThatThrownBy(() -> service.assign(101L, dto))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.role-field-rule.duplicate"));
        verify(sysRoleService, never()).incrementVersion(anyLong(), any(), anyInt());
        verify(repository, never()).removeByIds(any());
        verify(repository, never()).saveAll(any());
    }

    @Test
    void assignValidatesDefinitionVersionsSnapshotAndPreservesDisabledRules() {
        SysCustomFieldDef cost = new SysCustomFieldDef();
        cost.setId(10001L);
        cost.setVersion(2);
        cost.setEntityCode(RESOURCE_CODE);
        cost.setFieldKey("purchase_cost");
        cost.setLabel("采购成本");
        cost.setPermissionControlled(true);
        when(customFieldDefRepository.findControlledEnabledByEntityCodes(any())).thenReturn(List.of(cost));

        List<SysFieldResourceVO> resources = service.listResources();
        assertThat(resources.getFirst().fields())
            .anySatisfy(f -> {
                assertThat(f.fieldKey()).isEqualTo("ext.purchase_cost");
                assertThat(f.custom()).isTrue();
                assertThat(f.definitionId()).isEqualTo(10001L);
                assertThat(f.definitionVersion()).isEqualTo(2);
            });

        // 过期目录版本快照被拒绝
        SysRoleFieldRuleAssignDTO staleCatalog = new SysRoleFieldRuleAssignDTO();
        staleCatalog.setVersion(2);
        staleCatalog.setDefinitionVersions(Map.of(10001L, 1));
        staleCatalog.setRules(List.of());
        assertThatThrownBy(() -> service.assign(101L, staleCatalog))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> {
                assertThat(((BizException) ex).getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE);
                assertThat(((BizException) ex).getMessageKey()).isEqualTo("system.role-field-rule.catalog.changed");
            });

        // 停用字段已有规则不会被差量更新误删
        SysRoleFieldRule disabledRule = SysRoleFieldRule.of(101L, RESOURCE_CODE, "ext.archived_margin", "HIDDEN");
        disabledRule.setId(901L);
        SysRoleFieldRule activeRule = SysRoleFieldRule.of(101L, RESOURCE_CODE, "amount", "READ_ONLY");
        activeRule.setId(902L);
        when(repository.findByRoleId(101L)).thenReturn(List.of(disabledRule, activeRule));

        SysRoleFieldRuleAssignDTO dto = new SysRoleFieldRuleAssignDTO();
        dto.setVersion(2);
        dto.setDefinitionVersions(Map.of(10001L, 2));
        dto.setRules(List.of(item(RESOURCE_CODE, "ext.purchase_cost", "HIDDEN")));
        when(repository.removeByIds(List.of(902L))).thenReturn(0, 1);
        assertThatThrownBy(() -> service.assign(101L, dto))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));
        verify(repository, never()).saveAll(any());

        assertThat(service.assign(101L, dto)).isEqualTo(3);
        verify(repository, never()).removeByRoleId(anyLong());
        verify(repository).saveAll(rulesCaptor.capture());
        assertThat(rulesCaptor.getValue())
            .extracting(SysRoleFieldRule::getFieldKey, SysRoleFieldRule::getPermissionLevel)
            .containsExactly(org.assertj.core.groups.Tuple.tuple("ext.purchase_cost", "HIDDEN"));
    }

    @Test
    void assignSkipsEditableDefaultRowsAndRejectsInvalidOrReadOnlyEditableSubmissions() {
        // 将可编辑字段改回 EDITABLE 时删除旧规则，恢复字段的默认权限
        SysRoleFieldRule existing = SysRoleFieldRule.of(101L, RESOURCE_CODE, "amount", "HIDDEN");
        existing.setId(88L);
        when(repository.findByRoleId(101L)).thenReturn(List.of(existing));
        SysRoleFieldRuleAssignDTO restoreDefault = new SysRoleFieldRuleAssignDTO();
        restoreDefault.setVersion(2);
        restoreDefault.setDefinitionVersions(Map.of());
        restoreDefault.setRules(List.of(item(RESOURCE_CODE, "amount", "EDITABLE")));
        when(repository.removeByIds(List.of(88L))).thenReturn(1);
        service.assign(101L, restoreDefault);
        verify(repository).removeByIds(List.of(88L));
        verify(repository, never()).saveAll(any());

        // editable=false 的只读展示字段不允许配置为 EDITABLE
        SysRoleFieldRuleAssignDTO invalidReadOnly = new SysRoleFieldRuleAssignDTO();
        invalidReadOnly.setVersion(2);
        invalidReadOnly.setDefinitionVersions(Map.of());
        invalidReadOnly.setRules(List.of(item(RESOURCE_CODE, "status", "EDITABLE")));
        assertThatThrownBy(() -> service.assign(101L, invalidReadOnly))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.role-field-rule.readonly-field.not-editable");

        // 未注册字段应被拒绝
        SysRoleFieldRuleAssignDTO unknownField = new SysRoleFieldRuleAssignDTO();
        unknownField.setVersion(2);
        unknownField.setDefinitionVersions(Map.of());
        unknownField.setRules(List.of(item(RESOURCE_CODE, "unknown", "HIDDEN")));
        assertThatThrownBy(() -> service.assign(101L, unknownField))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.role-field-rule.field.unknown");
    }

    @Test
    void builtinAdminRoleReturnsVersionWithEmptyRulesAndCannotBeModified() {
        SysRole admin = new SysRole();
        admin.setId(7L);
        admin.setVersion(5);
        when(sysRoleService.requireCurrentContextRole(7L)).thenReturn(admin);
        when(sysRoleService.isBuiltinAdminRole(admin)).thenReturn(true);

        var result = service.listByRoleId(7L);
        assertThat(result.version()).isEqualTo(5);
        assertThat(result.rules()).isEmpty();
        SysRoleFieldRuleAssignDTO dto = new SysRoleFieldRuleAssignDTO();
        dto.setVersion(5);
        dto.setRules(List.of());
        assertThatThrownBy(() -> service.assign(7L, dto))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> assertThat(((BizException) ex).getResultCode())
                .isEqualTo(ResultCode.API_PERMISSION_DENIED));
        verifyNoInteractions(repository, authorizer);
    }

    @Test
    void nonAdminCannotAssignOrOmitFieldsExceedingOwnEffectiveLevel() {
        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(20L)
            .account("iamUser")
            .realName("普通授权员")
            .roleCodes(List.of("IAM_ADMIN"))
            .timeZone(TimeZones.DEFAULT_ID)
            .build());
        WorkspaceTestSupport.enter(9L);
        when(authorizer.getResourceLevels(RESOURCE_CODE)).thenReturn(Map.of(
            "amount", FieldPermissionLevel.READ_ONLY,
            "status", FieldPermissionLevel.READ_ONLY));

        // 显式授权超出自身 READ_ONLY 级别被拒绝
        SysRoleFieldRuleAssignDTO wider = new SysRoleFieldRuleAssignDTO();
        wider.setVersion(2);
        wider.setDefinitionVersions(Map.of());
        wider.setRules(List.of(item(RESOURCE_CODE, "amount", "EDITABLE")));
        assertThatThrownBy(() -> service.assign(101L, wider))
            .isInstanceOf(BizException.class)
            .satisfies(ex -> {
                BizException biz = (BizException) ex;
                assertThat(biz.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED);
                assertThat(biz.getMessageKey()).isEqualTo("system.role-field-rule.exceeds-holder");
            });

        // 省略字段默认按 EDITABLE 判定，同样超过操作者自身 READ_ONLY 级别而被拒绝
        SysRoleFieldRuleAssignDTO omitted = new SysRoleFieldRuleAssignDTO();
        omitted.setVersion(2);
        omitted.setDefinitionVersions(Map.of());
        omitted.setRules(List.of());
        assertThatThrownBy(() -> service.assign(101L, omitted))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("system.role-field-rule.exceeds-holder");
        verify(sysRoleService, never()).incrementVersion(anyLong(), any(), anyInt());

        // 授予不高于自身级别的 READ_ONLY 与 HIDDEN 规则放行并保存
        SysRoleFieldRuleAssignDTO within = new SysRoleFieldRuleAssignDTO();
        within.setVersion(2);
        within.setDefinitionVersions(Map.of());
        within.setRules(List.of(
            item(RESOURCE_CODE, "amount", "READ_ONLY"),
            item(RESOURCE_CODE, "status", "HIDDEN")));
        service.assign(101L, within);
        verify(repository).saveAll(rulesCaptor.capture());
        assertThat(rulesCaptor.getValue())
            .extracting(SysRoleFieldRule::getFieldKey, SysRoleFieldRule::getPermissionLevel)
            .containsExactlyInAnyOrder(
                org.assertj.core.groups.Tuple.tuple("amount", "READ_ONLY"),
                org.assertj.core.groups.Tuple.tuple("status", "HIDDEN"));
    }

    @Test
    void assignDtoValidationGuardsNullListNullItemAndBlankFields() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            SysRoleFieldRuleAssignDTO nullRules = new SysRoleFieldRuleAssignDTO();
            assertThat(factory.getValidator().validate(nullRules))
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains(
                    "{system.role-field-rule.validation.rules.required}",
                    "{system.role-field-rule.validation.definition-versions.required}");

            SysRoleFieldRuleAssignDTO nullItem = new SysRoleFieldRuleAssignDTO();
            nullItem.setRules(Arrays.asList((SysRoleFieldRuleAssignDTO.Item) null));
            assertThat(factory.getValidator().validate(nullItem))
                .extracting(ConstraintViolation::getMessageTemplate)
                .contains("{system.role-field-rule.validation.item.required}");

            SysRoleFieldRuleAssignDTO blankFields = new SysRoleFieldRuleAssignDTO();
            blankFields.setVersion(0);
            blankFields.setDefinitionVersions(Map.of());
            blankFields.setRules(List.of(item("", " ", null)));
            assertThat(factory.getValidator().validate(blankFields))
                .extracting(ConstraintViolation::getMessageTemplate)
                .containsExactlyInAnyOrder(
                    "{system.role-field-rule.validation.resource-code.required}",
                    "{system.role-field-rule.validation.field-key.required}",
                    "{system.role-field-rule.validation.permission-level.required}");
        }
    }

    private static SysRoleFieldRuleAssignDTO.Item item(String resourceCode, String fieldKey, String level) {
        SysRoleFieldRuleAssignDTO.Item item = new SysRoleFieldRuleAssignDTO.Item();
        item.setResourceCode(resourceCode);
        item.setFieldKey(fieldKey);
        item.setPermissionLevel(level);
        return item;
    }

    /**
     * 含可编辑与只读字段的测试资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = RESOURCE_CODE, labelKey = "data-resource.sales.order")
    private static final class FixtureResourceVO {

        /** 可编辑金额字段 */
        @FieldProtected(labelKey = "sales.order.export.amount")
        private String amount;

        /** 只读展示状态字段 */
        @FieldProtected(labelKey = "sales.order.export.status", editable = false)
        private String status;
    }
}
