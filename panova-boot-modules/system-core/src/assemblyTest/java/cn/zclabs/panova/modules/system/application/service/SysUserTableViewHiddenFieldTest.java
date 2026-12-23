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
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterViewType;
import cn.zclabs.panova.common.filter.TableSort;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.modules.system.application.assembler.SysUserTableViewAssembler;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewConfigDTO;
import cn.zclabs.panova.modules.system.application.dto.user.view.SysUserTableViewCreateDTO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserTableViewVO;
import cn.zclabs.panova.modules.system.domain.entity.SysUserTableView;
import cn.zclabs.panova.modules.system.domain.repository.SysUserTableViewRepository;
import cn.zclabs.panova.modules.system.domain.setting.TableFilterSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.UserTableViewCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 校验用户表格视图对隐藏字段的读取降级与写入拦截
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
class SysUserTableViewHiddenFieldTest {

    /**
     * 演示资源编码
     */
    private static final String RESOURCE_CODE = "test.view-hidden.order";

    /**
     * 演示表格标识
     */
    private static final String TABLE_KEY = "workspace.test.view-hidden.order";

    /** 用户表格视图仓储替身 */
    private SysUserTableViewRepository repository;

    /** 设置值服务替身 */
    private SysSettingValueService settingValueService;

    /** 表格筛选字段服务替身 */
    private SysTableFilterFieldService filterFieldService;

    /** 表格筛选编译器替身 */
    private TableFilterCompiler compiler;

    /** 单次请求编译会话替身 */
    private TableFilterCompiler.Session session;

    /** 初始化和视图回读共享的筛选目录 */
    private SysTableFilterFieldService.RuntimeFields fields;

    /** 视图缓存替身 */
    private UserTableViewCache viewCache;

    /** 被测用户表格视图服务 */
    private SysUserTableViewService service;

    @BeforeEach
    void setUp() {
        var messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        new I18nUtils(messages);

        repository = mock(SysUserTableViewRepository.class);
        settingValueService = mock(SysSettingValueService.class);
        filterFieldService = mock(SysTableFilterFieldService.class);
        compiler = mock(TableFilterCompiler.class);
        session = mock(TableFilterCompiler.Session.class);
        viewCache = mock(UserTableViewCache.class);
        when(compiler.openSession(TABLE_KEY)).thenReturn(session);
        var table = FilterableTableDefinition.builder().tableKey(TABLE_KEY).fields(List.of()).build();
        fields = new SysTableFilterFieldService.RuntimeFields(table, List.of(), List.of(),
            Set.of("amount", "ext.secret_cost"));
        when(compiler.openViewSession(eq(table), any())).thenReturn(session);
        when(settingValueService.getPlatformTableFilterSetting()).thenReturn(TableFilterSetting.defaultSetting());

        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "amount", FieldPermissionLevel.HIDDEN,
            "ext.secret_cost", FieldPermissionLevel.HIDDEN);
        FieldPermissionRegistry registry = new FieldPermissionRegistry(List.of(FixtureViewOrderVO.class));
        service = new SysUserTableViewService(
            repository,
            Mappers.getMapper(SysUserTableViewAssembler.class),
            settingValueService,
            filterFieldService,
            authorizer,
            registry,
            compiler,
            viewCache);
        WorkspaceTestSupport.enter(9L);
        WorkspaceTestSupport.bindUser(new UserContext(7L, "staff", "业务员", null, null,
            List.of(), List.of(), List.of(), null, null, List.of(), 9L, null, List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void listRedactsViewConfigWhenHiddenFieldAppearsInFilterSortOrVisibleKeys() {
        FilterExpression.Rule nestedRule = new FilterExpression.Rule();
        nestedRule.setFieldKey("ext.secret_cost");
        nestedRule.setOperator(FilterOperator.EQ);
        nestedRule.setValue("100");
        FilterExpression.Group nestedGroup = new FilterExpression.Group();
        nestedGroup.setLogic(FilterExpression.Logic.OR);
        nestedGroup.setChildren(List.of(nestedRule));
        FilterExpression.Group root = new FilterExpression.Group();
        root.setLogic(FilterExpression.Logic.AND);
        root.setChildren(List.of(nestedGroup));

        SysUserTableView hiddenFilterView = SysUserTableView.builder()
            .id(1L).userId(7L).tenantId(9L).tableKey(TABLE_KEY)
            .name("旧筛选").viewType(FilterViewType.ADVANCED.name())
            .viewConfig(JsonUtils.toJson(new SysUserTableViewConfigDTO(List.of(), root, List.of())))
            .build();
        SysUserTableView hiddenSortView = SysUserTableView.builder()
            .id(2L).userId(7L).tenantId(9L).tableKey(TABLE_KEY)
            .name("旧排序").viewType(FilterViewType.BASIC.name())
            .viewConfig(JsonUtils.toJson(new SysUserTableViewConfigDTO(
                List.of("billNo"), new FilterExpression.Group(), List.of(new TableSort("amount", TableSort.Direction.ASC)))))
            .build();
        when(viewCache.get(eq(7L), eq(9L), eq(TABLE_KEY), any()))
            .thenReturn(List.of(hiddenFilterView, hiddenSortView));

        List<SysUserTableViewVO> result = service.list(fields);

        assertThat(result).hasSize(2).allSatisfy(item -> {
            assertThat(item.compatible()).isFalse();
            assertThat(item.viewConfig()).isNull();
            assertThat(item.invalidReason()).isNotBlank();
        });
        verify(repository, never()).update(any());
        verify(repository, never()).remove(any(), any(), any(), any(), any());
    }

    @Test
    void disabledCustomFieldNoLongerInHiddenGroupDoesNotExposeSavedConditions() {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("ext.retired");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue("1010.20");
        FilterExpression.Group filter = new FilterExpression.Group();
        filter.setLogic(FilterExpression.Logic.AND);
        filter.setChildren(List.of(rule));
        SysUserTableView view = SysUserTableView.builder()
            .id(3L).userId(7L).tenantId(9L).tableKey(TABLE_KEY).name("历史筛选")
            .viewType(FilterViewType.ADVANCED.name())
            .viewConfig(JsonUtils.toJson(new SysUserTableViewConfigDTO(List.of(), filter, List.of())))
            .build();
        when(viewCache.get(eq(7L), eq(9L), eq(TABLE_KEY), any())).thenReturn(List.of(view));
        when(session.hasField("ext.retired")).thenReturn(false, true);

        SysUserTableViewVO unavailable = service.list(fields).getFirst();
        assertThat(unavailable.compatible()).isFalse();
        assertThat(unavailable.viewConfig()).isNull();
        assertThat(unavailable.invalidReason()).doesNotContain("1010.20");

        // 字段重新启用且恢复筛选权限后，原视图仍可使用
        SysUserTableViewVO available = service.list(fields).getFirst();
        assertThat(available.compatible()).isTrue();
        assertThat(available.viewConfig()).isNotNull();
    }

    @Test
    void createRejectsHiddenFieldAndDisallowedVisibleFieldKey() {
        FilterExpression.Rule hiddenRule = new FilterExpression.Rule();
        hiddenRule.setFieldKey("ext.secret_cost");
        hiddenRule.setOperator(FilterOperator.EQ);
        hiddenRule.setValue("1");
        FilterExpression.Group hiddenFilter = new FilterExpression.Group();
        hiddenFilter.setLogic(FilterExpression.Logic.AND);
        hiddenFilter.setChildren(List.of(hiddenRule));
        SysUserTableViewCreateDTO hiddenCreate = new SysUserTableViewCreateDTO(
            TABLE_KEY, "敏感视图", FilterViewType.BASIC,
            new SysUserTableViewConfigDTO(List.of(), hiddenFilter, List.of()), 0, 0);

        assertThatThrownBy(() -> service.create(hiddenCreate))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(ex.getMessageKey()).isEqualTo("system.table-view.hidden-field.incompatible");
            });

        when(filterFieldService.listCompilableFields(TABLE_KEY)).thenReturn(Map.of());
        SysUserTableViewCreateDTO disallowedKey = new SysUserTableViewCreateDTO(
            TABLE_KEY, "未开放列", FilterViewType.BASIC,
            new SysUserTableViewConfigDTO(List.of("internalCode"), new FilterExpression.Group(), List.of()), 0, 0);

        assertThatThrownBy(() -> service.create(disallowedKey))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(ex.getMessageKey()).isEqualTo("system.table-filter.field.invalid");
            });
        verify(repository, never()).save(any());
    }

    /**
     * 视图隐藏字段校验测试用资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @FieldPermissionResource(resourceCode = RESOURCE_CODE, labelKey = "data-resource.sales.order", tableKey = TABLE_KEY)
    private static final class FixtureViewOrderVO {

        /** 受控金额字段 */
        @FieldProtected(labelKey = "sales.order.export.amount")
        private String amount;
    }
}
