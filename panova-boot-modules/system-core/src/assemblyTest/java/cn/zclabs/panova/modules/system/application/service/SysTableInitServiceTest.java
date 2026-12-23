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
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.api.customfield.spi.CustomFieldEntityProvider;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import cn.zclabs.panova.modules.system.application.assembler.SysCustomFieldDefAssembler;
import cn.zclabs.panova.modules.system.application.dto.table.SysTableInitQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableCustomFieldVO;
import cn.zclabs.panova.modules.system.controller.vo.table.SysTableInitVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableLayoutVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 统一表格初始化服务测试，覆盖纯布局、残缺登记拦截、鉴权失败不降级、方案 B 分组与受限标识
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
class SysTableInitServiceTest {

    /**
     * 演示资源与实体编码
     */
    private static final String RESOURCE_CODE = "test.table-init.order";

    /**
     * 演示表格标识
     */
    private static final String TABLE_KEY = "workspace.test.table-init.order";

    /**
     * 演示租户 ID
     */
    private static final Long TENANT_ID = 100L;

    /** 表格筛选注册表替身 */
    private FilterableTableRegistry filterableTableRegistry;

    /** 自定义字段定义仓储替身 */
    private SysCustomFieldDefRepository customFieldDefRepository;

    /** 表格筛选字段服务替身 */
    private SysTableFilterFieldService filterFieldService;

    /** 用户列布局服务替身 */
    private SysUserTableLayoutService layoutService;

    /** 用户表格视图服务替身 */
    private SysUserTableViewService viewService;

    /** 字段权限授权器替身 */
    private FieldPermissionAuthorizer authorizer;

    /** 被测统一表格初始化服务 */
    private SysTableInitService service;

    @BeforeEach
    void setUp() {
        filterableTableRegistry = mock(FilterableTableRegistry.class);
        customFieldDefRepository = mock(SysCustomFieldDefRepository.class);
        filterFieldService = mock(SysTableFilterFieldService.class);
        layoutService = mock(SysUserTableLayoutService.class);
        viewService = mock(SysUserTableViewService.class);
        authorizer = mock(FieldPermissionAuthorizer.class);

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
                return TABLE_KEY;
            }
        };
        CustomFieldEntityRegistry customRegistry = new CustomFieldEntityRegistry(List.of(provider));
        FieldPermissionRegistry fpRegistry = new FieldPermissionRegistry(List.of(FixtureOrderVO.class));
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(
            fpRegistry, customRegistry, customFieldDefRepository);
        service = new SysTableInitService(
            customRegistry, fpRegistry, filterableTableRegistry,
            authorizer, catalog, Mappers.getMapper(SysCustomFieldDefAssembler.class),
            filterFieldService, layoutService, viewService);
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void returnsLayoutOnlyForUnregisteredTable() {
        String plainKey = "workspace.plain.table";
        SysUserTableLayoutVO layout = SysUserTableLayoutVO.builder().version(2).build();
        when(filterableTableRegistry.findByTableKey(plainKey)).thenReturn(Optional.empty());
        when(layoutService.getCurrentUserLayout(plainKey)).thenReturn(layout);

        SysTableInitVO result = service.initialize(new SysTableInitQueryDTO(plainKey));

        assertThat(result.layout()).isSameAs(layout);
        assertThat(result.filter()).isNull();
        assertThat(result.fieldPermissions().editable()).isEmpty();
        assertThat(result.fieldPermissions().readOnly()).isEmpty();
        assertThat(result.fieldPermissions().hidden()).isEmpty();
        assertThat(result.customFields()).isEmpty();
        assertThat(result.createRestricted()).isFalse();
        assertThat(result.importRestricted()).isFalse();
        verifyNoInteractions(filterFieldService, viewService, authorizer);
    }

    @Test
    void rejectsIncompleteRegistrationWithoutDowngradingToLayoutOnly() {
        when(filterableTableRegistry.findByTableKey(TABLE_KEY)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.initialize(new SysTableInitQueryDTO(TABLE_KEY)))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.INTERNAL_ERROR);
                assertThat(ex.getMessageKey()).isEqualTo("system.table-init.registration.incomplete");
            });
        verifyNoInteractions(layoutService);
    }

    @Test
    void propagatesAccessDeniedWithoutDowngrading() {
        when(filterableTableRegistry.findByTableKey(TABLE_KEY))
            .thenReturn(Optional.of(mock(FilterableTableDefinition.class)));
        doThrow(BizException.i18n(ResultCode.API_PERMISSION_DENIED, "common.forbidden"))
            .when(filterableTableRegistry).requireAccessible(TABLE_KEY);

        assertThatThrownBy(() -> service.initialize(new SysTableInitQueryDTO(TABLE_KEY)))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.API_PERMISSION_DENIED));
        verifyNoInteractions(layoutService, filterFieldService, viewService);
    }

    @Test
    void rejectsMissingControlledKeyInsteadOfApplyingEditableDefault() {
        when(filterableTableRegistry.findByTableKey(TABLE_KEY))
            .thenReturn(Optional.of(mock(FilterableTableDefinition.class)));
        when(customFieldDefRepository.findEnabledByEntityCode(RESOURCE_CODE))
            .thenReturn(List.of(customField(9L, "cost", true)));
        when(authorizer.getResourceLevels(RESOURCE_CODE)).thenReturn(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.EDITABLE,
            "remark", FieldPermissionLevel.EDITABLE));

        assertThatThrownBy(() -> service.initialize(new SysTableInitQueryDTO(TABLE_KEY)))
            .isInstanceOfSatisfying(BizException.class, ex ->
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.INTERNAL_ERROR));
    }

    @Test
    void groupsPermissionsHidesHiddenCustomFieldsAndReportsRestrictedFlags() {
        when(filterableTableRegistry.findByTableKey(TABLE_KEY))
            .thenReturn(Optional.of(mock(FilterableTableDefinition.class)));
        when(layoutService.getCurrentUserLayout(TABLE_KEY))
            .thenReturn(SysUserTableLayoutVO.builder().version(1).build());

        SysCustomFieldDef visiblePlain = customField(1L, "season", false);
        SysCustomFieldDef visibleReadOnly = customField(2L, "margin_rate", true);
        SysCustomFieldDef hiddenCost = customField(3L, "secret_cost", true);
        when(customFieldDefRepository.findEnabledByEntityCode(RESOURCE_CODE))
            .thenReturn(List.of(visiblePlain, visibleReadOnly, hiddenCost));
        when(authorizer.getResourceLevels(RESOURCE_CODE)).thenReturn(Map.of(
            "billType", FieldPermissionLevel.EDITABLE,
            "amount", FieldPermissionLevel.READ_ONLY,
            "remark", FieldPermissionLevel.HIDDEN,
            "ext.margin_rate", FieldPermissionLevel.READ_ONLY,
            "ext.secret_cost", FieldPermissionLevel.HIDDEN));

        SysTableInitVO result = service.initialize(new SysTableInitQueryDTO(TABLE_KEY));

        verify(filterableTableRegistry).requireAccessible(TABLE_KEY);
        verify(customFieldDefRepository).findEnabledByEntityCode(RESOURCE_CODE);
        assertThat(result.fieldPermissions().editable()).containsExactly("billType");
        assertThat(result.fieldPermissions().readOnly()).containsExactly("amount", "ext.margin_rate");
        assertThat(result.fieldPermissions().hidden()).containsExactly("remark", "ext.secret_cost");
        assertThat(result.customFields())
            .extracting(SysTableCustomFieldVO::fieldKey)
            .containsExactly("season", "margin_rate");
        assertThat(result.createRestricted()).isTrue();
        assertThat(result.importRestricted()).isTrue();
    }

    @Test
    void requiredCustomFieldSeparatesManualCreationFromImport() {
        FilterableTableDefinition table = mock(FilterableTableDefinition.class);
        when(filterableTableRegistry.findByTableKey(TABLE_KEY)).thenReturn(Optional.of(table));
        when(filterableTableRegistry.requireAccessible(TABLE_KEY)).thenReturn(table);
        SysCustomFieldDef cost = customField(3L, "cost", true);
        cost.setRequired(true);
        when(customFieldDefRepository.findEnabledByEntityCode(RESOURCE_CODE)).thenReturn(List.of(cost));
        Map<String, FieldPermissionLevel> levels = new HashMap<>();
        for (String key : List.of("billType", "amount", "remark", "ext.cost")) {
            levels.put(key, FieldPermissionLevel.EDITABLE);
        }
        when(authorizer.getResourceLevels(RESOURCE_CODE)).thenReturn(levels);
        SysTableInitVO editable = service.initialize(new SysTableInitQueryDTO(TABLE_KEY));
        assertThat(editable.createRestricted()).isFalse();
        assertThat(editable.importRestricted()).isTrue();

        levels.put("ext.cost", FieldPermissionLevel.HIDDEN);
        SysTableInitVO hidden = service.initialize(new SysTableInitQueryDTO(TABLE_KEY));
        assertThat(hidden.createRestricted()).isTrue();
        assertThat(hidden.importRestricted()).isTrue();
        assertThat(hidden.customFields()).isEmpty();
    }

    /**
     * 构造启用的自定义字段测试定义
     *
     * @param id                   主键 ID
     * @param fieldKey             字段键
     * @param permissionControlled 是否开启字段权限
     * @return {@link SysCustomFieldDef} 自定义字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static SysCustomFieldDef customField(Long id, String fieldKey, boolean permissionControlled) {
        SysCustomFieldDef def = new SysCustomFieldDef();
        def.setId(id);
        def.setEntityCode(RESOURCE_CODE);
        def.setFieldKey(fieldKey);
        def.setLabel(fieldKey);
        def.setFieldType(CustomFieldType.TEXT);
        def.setRequired(false);
        def.setShowInTable(true);
        def.setFilterable(true);
        def.setPermissionControlled(permissionControlled);
        def.setStatus(CommonStatus.ENABLED.getCode());
        def.setSort(0);
        def.setVersion(0);
        return def;
    }

    /**
     * 统一初始化测试用字段权限资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @FieldPermissionResource(resourceCode = RESOURCE_CODE, labelKey = "data-resource.sales.order", tableKey = TABLE_KEY)
    private static final class FixtureOrderVO {

        /** 必填单据类型字段 */
        @FieldProtected(labelKey = "sales.order.export.billType", required = true)
        private String billType;

        /** 必填金额字段 */
        @FieldProtected(labelKey = "sales.order.export.amount", required = true)
        private String amount;

        /** 可选备注字段 */
        @FieldProtected(labelKey = "sales.order.export.remark")
        private String remark;
    }
}
