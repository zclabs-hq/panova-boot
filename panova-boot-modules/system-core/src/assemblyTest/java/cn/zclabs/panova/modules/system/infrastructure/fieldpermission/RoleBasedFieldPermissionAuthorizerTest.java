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

package cn.zclabs.panova.modules.system.infrastructure.fieldpermission;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 验证多角色字段限制、默认权限、内置管理员豁免和请求内缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@ExtendWith(MockitoExtension.class)
class RoleBasedFieldPermissionAuthorizerTest {

    /**
     * 测试资源编码，保证在 modules 扫描范围内全局唯一
     */
    private static final String RESOURCE_CODE = "test.field-authorizer";

    @Mock
    private SysRoleFieldRuleRepository repository;

    @Mock
    private SysCustomFieldDefRepository customFieldDefRepository;

    /**
     * 被测授权器
     */
    private RoleBasedFieldPermissionAuthorizer authorizer;

    @BeforeEach
    void setUp() {
        FieldPermissionRegistry registry = new FieldPermissionRegistry(List.of(FixtureOrderVO.class));
        CustomFieldEntityProvider provider = new CustomFieldEntityProvider() {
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
                return "test.field-authorizer.table";
            }
        };
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(
            registry, new CustomFieldEntityRegistry(List.of(provider)), customFieldDefRepository);
        authorizer = new RoleBasedFieldPermissionAuthorizer(repository, catalog);
        UserContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
        UserContextHolder.clear();
    }

    @Test
    void builtinPlatformAndTenantAdminsAreAlwaysEditableWithoutQueryingRepository() {
        bindUser(1L, List.of(10L), List.of(RoleCode.PLATFORM_ADMIN.getCode()), null);
        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.EDITABLE,
            "remark", FieldPermissionLevel.EDITABLE,
            "displayOnly", FieldPermissionLevel.READ_ONLY));

        bindUser(2L, List.of(20L), List.of(RoleCode.TENANT_ADMIN.getCode()), 9L);
        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.EDITABLE,
            "remark", FieldPermissionLevel.EDITABLE,
            "displayOnly", FieldPermissionLevel.READ_ONLY));
        verifyNoInteractions(repository);
    }

    @Test
    void unconfiguredFieldsAndEmptyRolesFallbackToDefaultLevels() {
        bindUser(3L, List.of(101L), List.of("SALES_STAFF"), 9L);
        when(repository.findByRoleIdsAndResource(List.of(101L), RESOURCE_CODE)).thenReturn(List.of());

        Map<String, FieldPermissionLevel> levels = authorizer.getResourceLevels(RESOURCE_CODE);

        assertThat(levels).containsExactlyInAnyOrderEntriesOf(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.EDITABLE,
            "remark", FieldPermissionLevel.EDITABLE,
            "displayOnly", FieldPermissionLevel.READ_ONLY));
        assertThat(authorizer.getLevel(RESOURCE_CODE, "amount")).isEqualTo(FieldPermissionLevel.EDITABLE);

        // 无角色用户不查库，直接返回默认级别
        bindUser(6L, List.of(), List.of(), 9L);
        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.EDITABLE,
            "remark", FieldPermissionLevel.EDITABLE,
            "displayOnly", FieldPermissionLevel.READ_ONLY));
    }

    @Test
    void commonRoleWithoutRulesCannotCancelAnotherRolesRestrictions() {
        bindUser(4L, List.of(102L, 101L), List.of(RoleCode.COMMON_USER.getCode(), "SALES_STAFF"), 9L);
        when(repository.findByRoleIdsAndResource(List.of(101L, 102L), RESOURCE_CODE)).thenReturn(List.of(
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "amount", "HIDDEN"),
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "remark", "READ_ONLY"),
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "displayOnly", "HIDDEN")));

        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).containsExactlyInAnyOrderEntriesOf(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.READ_ONLY,
            "displayOnly", FieldPermissionLevel.HIDDEN));
    }

    @Test
    void strictestRuleWinsRegardlessOfReadOrder() {
        bindUser(4L, List.of(101L, 102L), List.of("SALES_STAFF", "FINANCE"), 9L);
        List<SysRoleFieldRule> rules = List.of(
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "amount", "HIDDEN"),
            SysRoleFieldRule.of(102L, RESOURCE_CODE, "amount", "READ_ONLY"),
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "billType", "EDITABLE"),
            SysRoleFieldRule.of(102L, RESOURCE_CODE, "billType", "HIDDEN"),
            SysRoleFieldRule.of(101L, RESOURCE_CODE, "remark", "READ_ONLY"),
            SysRoleFieldRule.of(102L, RESOURCE_CODE, "remark", "EDITABLE"),
            SysRoleFieldRule.of(102L, RESOURCE_CODE, "displayOnly", "EDITABLE"));
        when(repository.findByRoleIdsAndResource(List.of(101L, 102L), RESOURCE_CODE))
            .thenReturn(rules).thenReturn(rules.reversed());

        Map<String, FieldPermissionLevel> expected = Map.of(
            "billType", FieldPermissionLevel.HIDDEN,
            "amount", FieldPermissionLevel.HIDDEN,
            "remark", FieldPermissionLevel.READ_ONLY,
            "displayOnly", FieldPermissionLevel.READ_ONLY);
        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).isEqualTo(expected);
        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).isEqualTo(expected);
        verify(repository, times(2)).findByRoleIdsAndResource(List.of(101L, 102L), RESOURCE_CODE);
    }

    @Test
    void repeatedAdminReadsReuseDefaultsAndRoleChangesInTheSameRequestReloadRules() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        bindUser(5L, List.of(201L), List.of(RoleCode.TENANT_ADMIN.getCode()), 9L);
        Map<String, FieldPermissionLevel> defaults = authorizer.getResourceLevels(RESOURCE_CODE);
        assertThat(authorizer.getResourceLevels(RESOURCE_CODE)).isSameAs(defaults);
        assertThat(defaults).containsEntry("displayOnly", FieldPermissionLevel.READ_ONLY);

        bindUser(5L, List.of(202L), List.of("SALES_STAFF"), 9L);
        when(repository.findByRoleIdsAndResource(List.of(202L), RESOURCE_CODE))
            .thenReturn(List.of(SysRoleFieldRule.of(202L, RESOURCE_CODE, "amount", "HIDDEN")));
        assertThat(authorizer.getLevel(RESOURCE_CODE, "amount")).isEqualTo(FieldPermissionLevel.HIDDEN);
        bindUser(5L, List.of(203L), List.of("SALES_VIEWER"), 9L);
        when(repository.findByRoleIdsAndResource(List.of(203L), RESOURCE_CODE))
            .thenReturn(List.of(SysRoleFieldRule.of(203L, RESOURCE_CODE, "amount", "READ_ONLY")));
        assertThat(authorizer.getLevel(RESOURCE_CODE, "amount")).isEqualTo(FieldPermissionLevel.READ_ONLY);
    }

    @Test
    void requestCacheReusesResultWithinSameHttpRequestAndReloadsOnNextRequest() {
        bindUser(5L, List.of(201L), List.of("SALES_STAFF"), 9L);
        when(repository.findByRoleIdsAndResource(List.of(201L), RESOURCE_CODE))
            .thenReturn(List.of(SysRoleFieldRule.of(201L, RESOURCE_CODE, "amount", "HIDDEN")))
            .thenReturn(List.of(SysRoleFieldRule.of(201L, RESOURCE_CODE, "amount", "READ_ONLY")));

        // 同一请求内多次读取同一资源只查询一次仓储
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        assertThat(authorizer.getLevel(RESOURCE_CODE, "amount")).isEqualTo(FieldPermissionLevel.HIDDEN);
        assertThat(authorizer.getLevel(RESOURCE_CODE, "amount")).isEqualTo(FieldPermissionLevel.HIDDEN);
        verify(repository, times(1)).findByRoleIdsAndResource(List.of(201L), RESOURCE_CODE);

        // 下一个新请求重新查询仓储获取最新规则
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        assertThat(authorizer.getLevel(RESOURCE_CODE, "amount")).isEqualTo(FieldPermissionLevel.READ_ONLY);
        verify(repository, times(2)).findByRoleIdsAndResource(List.of(201L), RESOURCE_CODE);
    }

    @Test
    void restrictsCustomFieldsWithoutRestoringDisabledOrUncontrolledRules() {
        SysCustomFieldDef uncontrolled = customField(1L, "plain_note", false);
        SysCustomFieldDef hiddenCost = customField(2L, "secret_cost", true);
        SysCustomFieldDef readOnlyMargin = customField(3L, "gross_margin", true);
        when(customFieldDefRepository.findEnabledByEntityCode(RESOURCE_CODE))
            .thenReturn(List.of(uncontrolled, hiddenCost, readOnlyMargin));

        bindUser(8L, List.of(301L, 302L), List.of("ROLE_A", "ROLE_B"), 9L);
        when(repository.findByRoleIdsAndResource(List.of(301L, 302L), RESOURCE_CODE)).thenReturn(List.of(
            SysRoleFieldRule.of(301L, RESOURCE_CODE, "ext.secret_cost", "HIDDEN"),
            SysRoleFieldRule.of(302L, RESOURCE_CODE, "ext.secret_cost", "READ_ONLY"),
            SysRoleFieldRule.of(301L, RESOURCE_CODE, "ext.plain_note", "HIDDEN"),
            SysRoleFieldRule.of(301L, RESOURCE_CODE, "ext.disabled", "HIDDEN"),
            SysRoleFieldRule.of(302L, RESOURCE_CODE, "ext.gross_margin", "READ_ONLY")));

        Map<String, FieldPermissionLevel> levels = authorizer.getResourceLevels(RESOURCE_CODE);
        assertThat(levels)
            .containsEntry("ext.secret_cost", FieldPermissionLevel.HIDDEN)
            .containsEntry("ext.gross_margin", FieldPermissionLevel.READ_ONLY)
            .doesNotContainKeys("ext.plain_note", "ext.disabled");
        assertThat(authorizer.visibleCustomFieldKeys(RESOURCE_CODE))
            .isPresent()
            .get()
            .satisfies(keys -> assertThat(keys).containsExactlyInAnyOrder("plain_note", "gross_margin"));
    }

    private static SysCustomFieldDef customField(Long id, String key, boolean permissionControlled) {
        SysCustomFieldDef def = new SysCustomFieldDef();
        def.setId(id);
        def.setEntityCode(RESOURCE_CODE);
        def.setFieldKey(key);
        def.setLabel(key);
        def.setPermissionControlled(permissionControlled);
        def.setStatus(1);
        def.setVersion(0);
        return def;
    }

    private static void bindUser(Long userId, List<Long> roleIds, List<String> roleCodes, Long tenantId) {
        WorkspaceTestSupport.bindUser(new UserContext(userId, "user" + userId, "测试用户", null, null,
            roleIds, roleCodes, List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(tenantId);
    }

    /**
     * 测试用字段权限资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = RESOURCE_CODE, labelKey = "data-resource.sales.order")
    private static final class FixtureOrderVO {

        /** 单据类型 */
        @FieldProtected(labelKey = "sales.order.export.billType")
        private String billType;

        /** 金额 */
        @FieldProtected(labelKey = "sales.order.export.amount")
        private String amount;

        /** 备注 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private String remark;

        /** 只读展示字段 */
        @FieldProtected(labelKey = "sales.order.export.status", editable = false)
        private String displayOnly;
    }
}
