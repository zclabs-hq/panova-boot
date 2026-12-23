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
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.common.filter.FilterViewType;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.application.assembler.SysTableFilterFieldAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysUserTableViewAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewConfigDTO;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableViewRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import cn.zclabs.panova.modules.system.infrastructure.cache.UserTableViewCache;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.modules.system.infrastructure.tablefilter.SysFilterFieldConfigProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 展示字段和个人视图编译都从共享字段配置缓存读取，字段写入后在事务提交时清除这张表的缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class SysTableFilterFieldCacheTest {

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void displayAndViewCompilationReadSharedFieldCacheAndWriteEvictsIt() {
        FilterableTableRegistry registry = mock(FilterableTableRegistry.class);
        FilterFieldDefinition spec = FilterFieldDefinition.builder()
            .fieldKey("status").fieldName("状态").property("status")
            .valueKind(FilterValueKind.TEXT).scalarType(FilterScalarType.TEXT)
            .operators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .optionType(FilterOptionType.NONE).submitTarget(FilterSubmitTarget.FILTER)
            .advancedFilterable(true).build();
        FilterableTableDefinition table = FilterableTableDefinition.builder().tableKey("orders").workspaceType(WorkspaceType.TENANT)
            .fields(List.of(spec)).build();
        FilterableTableDefinition other = FilterableTableDefinition.builder().tableKey("customers").workspaceType(WorkspaceType.TENANT)
            .fields(List.of(spec)).build();
        when(registry.requireAccessible("orders")).thenReturn(table);
        when(registry.requireAccessible("customers")).thenReturn(other);
        SysTableFilterFieldVO config = SysTableFilterFieldVO.builder()
            .tableKey("orders").fieldKey("status").fieldName("状态")
            .valueKind(FilterValueKind.TEXT.name()).valueSource(FilterOptionType.NONE.name())
            .allowedOperators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .basicBarWidth(1).basicBarMaxWidth(2).filterActive(1)
            .submitTarget(FilterSubmitTarget.FILTER.name()).build();
        SysTableFilterFieldVO otherConfig = SysTableFilterFieldVO.builder()
            .tableKey("customers").fieldKey("status").fieldName("状态")
            .valueKind(FilterValueKind.TEXT.name()).valueSource(FilterOptionType.NONE.name())
            .allowedOperators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .basicBarWidth(1).basicBarMaxWidth(2).filterActive(1)
            .submitTarget(FilterSubmitTarget.FILTER.name()).build();
        TableFilterFieldCache fieldCache = mock(TableFilterFieldCache.class);
        when(fieldCache.get(eq("orders"), any())).thenReturn(List.of(config));
        when(fieldCache.get(eq("customers"), any())).thenReturn(List.of(otherConfig));
        SysTableFilterFieldRepository fields = mock(SysTableFilterFieldRepository.class);
        CustomFieldEntityRegistry entityRegistry = new CustomFieldEntityRegistry(List.of());
        FieldPermissionRegistry fieldPermissionRegistry = new FieldPermissionRegistry(List.of());
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(
            fieldPermissionRegistry, entityRegistry, mock(SysCustomFieldDefRepository.class));
        SysTableFilterFieldService fieldService = new SysTableFilterFieldService(
            entityRegistry, fieldPermissionRegistry, registry,
            mock(cn.zclabs.panova.infrastructure.log.OperationLogRecorder.class, RETURNS_MOCKS),
            fields,
            mock(SysTableFilterFieldAssembler.class),
            mock(cn.zclabs.panova.modules.system.api.dict.SysDictApi.class),
            FieldPermissionAuthorizer.ALLOW_ALL, catalog, fieldCache);
        @SuppressWarnings("unchecked")
        ObjectProvider<TableFilterLimitProvider> limits = mock(ObjectProvider.class);
        TableFilterCompiler compiler = new TableFilterCompiler(registry, new FilterFieldPlaceholder(),
            limits, new SysFilterFieldConfigProvider(fieldService));
        UserTableViewCache viewCache = mock(UserTableViewCache.class);
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("status");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue("active");
        FilterExpression.Group filter = new FilterExpression.Group();
        filter.setLogic(FilterExpression.Logic.AND);
        filter.setChildren(List.of(rule));
        SysUserTableView view = SysUserTableView.builder().id(1L).userId(7L).tenantId(8L)
            .tableKey("orders").viewType(FilterViewType.BASIC.name())
            .viewConfig(JsonUtils.toJson(new SysUserTableViewConfigDTO(List.of("status"), filter, List.of()))).build();
        when(viewCache.get(eq(7L), eq(8L), eq("orders"), any())).thenReturn(List.of(view));
        SysUserTableViewService viewService = new SysUserTableViewService(mock(SysUserTableViewRepository.class),
            mock(SysUserTableViewAssembler.class), mock(SysSettingValueService.class), fieldService,
            FieldPermissionAuthorizer.ALLOW_ALL, fieldPermissionRegistry, compiler, viewCache);
        WorkspaceTestSupport.enter(8L);
        WorkspaceTestSupport.bindUser(new UserContext(7L, "tester", "测试", null, null,
            List.of(), List.of(), List.of(), null, null, List.of(), null, null,
            List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));

        try (MockedStatic<I18nUtils> _ = org.mockito.Mockito.mockStatic(I18nUtils.class)) {
            var runtime = fieldService.loadRuntimeFields("orders");
            assertEquals(1, fieldService.listRuntimeFields(runtime).size());
            assertEquals(1, viewService.list(runtime).size());
            verify(fieldCache).get(eq("orders"), any());
            verify(registry).requireAccessible("orders");

            assertEquals(1, fieldService.listRuntimeFields(fieldService.loadRuntimeFields("customers")).size());
            verify(fieldCache, times(1)).get(eq("customers"), any());

            SysTableFilterField existing = SysTableFilterField.builder().id(5L)
                .tableKey("orders").fieldKey("status").build();
            when(fields.findById(5L)).thenReturn(existing);
            when(fields.update(any())).thenReturn(true);
            fieldService.updateFilterActive(5L, 0);
            verify(fieldCache).evictAfterCommit("orders");
            fieldService.loadRuntimeFields("orders");
            verify(fieldCache, times(2)).get(eq("orders"), any());
        }
    }

}
