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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeSqlParser;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.sales.domain.repository.SalesOrderRepository;
import cn.zclabs.panova.modules.sales.infrastructure.customfield.SalesOrderCustomFieldEntityProvider;
import cn.zclabs.panova.modules.system.api.dict.SysDictApi;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import cn.zclabs.panova.modules.system.application.assembler.SysTableFilterFieldAssembler;
import cn.zclabs.panova.modules.system.application.service.SysTableFilterFieldService;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterInitFieldVO;
import cn.zclabs.panova.modules.system.domain.entity.SysCustomFieldDef;
import cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTableFilterFieldRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.TableFilterFieldCache;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import cn.zclabs.panova.modules.system.infrastructure.tablefilter.SysFilterFieldConfigProvider;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.springframework.context.support.ResourceBundleMessageSource;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 自定义字段接入表格高级筛选的目录追加、参数化 JSONB 编译与防注入拦截测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class CustomFieldTableFilterTest {

    /**
     * 表格注册表替身
     */
    private FilterableTableRegistry tableRegistry;

    /**
     * 自定义字段定义仓储替身
     */
    private SysCustomFieldDefRepository customFieldRepository;

    /** 销售订单的自定义字段目录 */
    private final CustomFieldEntityRegistry entityRegistry = new CustomFieldEntityRegistry(List.of(
        new SalesOrderCustomFieldEntityProvider(new StaticListableBeanFactory().getBeanProvider(SalesOrderRepository.class))));

    /**
     * 筛选字段服务
     */
    private SysTableFilterFieldService filterFieldService;

    /**
     * 字段占位符生成器
     */
    private FilterFieldPlaceholder placeholder;

    /**
     * 被测筛选编译器
     */
    private TableFilterCompiler compiler;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        ResourceBundleMessageSource source = new ResourceBundleMessageSource();
        source.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        source.setDefaultEncoding("UTF-8");
        new I18nUtils(source);

        tableRegistry = mock(FilterableTableRegistry.class);
        FilterableTableDefinition tableDef = FilterableTableDefinition.builder()
            .tableKey(SalesTableKeys.ORDER)
            .fields(List.of())
            .sorting(true)
            .build();
        when(tableRegistry.requireAccessible(SalesTableKeys.ORDER)).thenReturn(tableDef);

        TableFilterFieldCache cache = mock(TableFilterFieldCache.class);
        when(cache.get(eq(SalesTableKeys.ORDER), any())).thenReturn(List.of());

        customFieldRepository = mock(SysCustomFieldDefRepository.class);
        FieldPermissionRegistry fieldPermissionRegistry = new FieldPermissionRegistry(List.of());
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(
            fieldPermissionRegistry, entityRegistry, customFieldRepository);
        filterFieldService = new SysTableFilterFieldService(
            entityRegistry,
            fieldPermissionRegistry,
            tableRegistry,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            mock(SysTableFilterFieldRepository.class),
            mock(SysTableFilterFieldAssembler.class),
            mock(SysDictApi.class),
            FieldPermissionAuthorizer.ALLOW_ALL,
            catalog,
            cache);

        placeholder = new FilterFieldPlaceholder();
        ObjectProvider<TableFilterLimitProvider> limitProvider = mock(ObjectProvider.class);
        compiler = new TableFilterCompiler(tableRegistry, placeholder, limitProvider,
            new SysFilterFieldConfigProvider(filterFieldService));
        WorkspaceTestSupport.enter(88L);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void compilesTextNumberDateAndBooleanCustomFieldsWithGuardedCastsAndParsableSql() throws Exception {
        when(customFieldRepository.findEnabledByEntityCode(SalesDataResources.ORDER)).thenReturn(List.of(
            customDef("season", "季节", CustomFieldType.TEXT),
            customDef("qty", "数量", CustomFieldType.NUMBER),
            customDef("delivery_date", "交货日", CustomFieldType.DATE),
            customDef("is_urgent", "加急", CustomFieldType.BOOLEAN)));

        // 验证运行时筛选目录同步返回 ext.<field_key>
        List<SysTableFilterInitFieldVO> runtimeFields = filterFieldService.listRuntimeFields(
            filterFieldService.loadRuntimeFields(SalesTableKeys.ORDER));
        assertThat(runtimeFields).extracting(SysTableFilterInitFieldVO::fieldKey)
            .containsExactly("ext.season", "ext.qty", "ext.delivery_date", "ext.is_urgent");

        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(
            rule("ext.season", FilterOperator.EQ, "SPRING"),
            rule("ext.qty", FilterOperator.GTE, 10),
            rule("ext.delivery_date", FilterOperator.EQ, "2026-12-20"),
            rule("ext.is_urgent", FilterOperator.EQ, true)));

        TableFilterSql compiled = compiler.openSession(SalesTableKeys.ORDER).compileFilter(group);
        String extPlaceholder = placeholder.field("extFields");

        // 所有 JSON 键与值均通过 params 绑定，SQL 中绝不拼接原始键名或用户输入值，且类型转换由 pg_input_is_valid 保护
        assertThat(compiled.getWhere())
            .contains("(" + extPlaceholder + " ->> #{filterSql.params.p0}) = #{filterSql.params.p1}")
            .contains("(CASE WHEN pg_input_is_valid((" + extPlaceholder + " ->> #{filterSql.params.p2}), 'numeric')"
                + " THEN (" + extPlaceholder + " ->> #{filterSql.params.p2})::numeric END) >= #{filterSql.params.p3}")
            .contains("(CASE WHEN pg_input_is_valid((" + extPlaceholder + " ->> #{filterSql.params.p4}), 'date')"
                + " THEN (" + extPlaceholder + " ->> #{filterSql.params.p4})::date END) = #{filterSql.params.p5}")
            .contains("(CASE WHEN pg_input_is_valid((" + extPlaceholder + " ->> #{filterSql.params.p6}), 'boolean')"
                + " THEN (" + extPlaceholder + " ->> #{filterSql.params.p6})::boolean END) = #{filterSql.params.p7}")
            .doesNotContain("season", "SPRING", "delivery_date", "is_urgent");

        assertThat(compiled.getParams())
            .containsEntry("p0", "season")
            .containsEntry("p1", "SPRING")
            .containsEntry("p2", "qty")
            .containsEntry("p3", 10L)
            .containsEntry("p4", "delivery_date")
            .containsEntry("p5", LocalDate.of(2026, 12, 20))
            .containsEntry("p6", "is_urgent")
            .containsEntry("p7", Boolean.TRUE);

        String boundSql = "SELECT id FROM sls_order WHERE 1 = 1" + compiled.getWhere()
            .replace(extPlaceholder, "ext_fields")
            .replaceAll("#\\{filterSql\\.params\\.p\\d+}", "?");
        assertThat(CCJSqlParserUtil.parse(boundSql)).isNotNull();
        DataScopeSqlParser.Result parsed = DataScopeSqlParser.parse(boundSql, "sls_order");
        assertThat(parsed.outcome()).isEqualTo(DataScopeSqlParser.Outcome.MATCHED);
    }

    @Test
    @SuppressWarnings("unchecked")
    void hidesFieldsMarkedHiddenByFieldPermissionFromRuntimeAndCompilableLists() {
        FilterFieldDefinition billTypeSpec = FilterFieldDefinition.builder()
            .fieldKey("billType").fieldName("单据类型").property("billType")
            .valueKind(FilterValueKind.OPTION).scalarType(FilterScalarType.TEXT)
            .operators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .optionType(FilterOptionType.NONE).submitTarget(FilterSubmitTarget.FILTER)
            .advancedFilterable(true).build();
        FilterFieldDefinition billNoSpec = FilterFieldDefinition.builder()
            .fieldKey("billNo").fieldName("单据号").property("billNo")
            .valueKind(FilterValueKind.TEXT).scalarType(FilterScalarType.TEXT)
            .operators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
            .optionType(FilterOptionType.NONE).submitTarget(FilterSubmitTarget.FILTER)
            .advancedFilterable(true).build();
        FilterableTableRegistry localRegistry = mock(FilterableTableRegistry.class);
        when(localRegistry.requireAccessible(SalesTableKeys.ORDER)).thenReturn(
            FilterableTableDefinition.builder()
                .tableKey(SalesTableKeys.ORDER)
                .fields(List.of(billTypeSpec, billNoSpec))
                .build());
        TableFilterFieldCache localCache = mock(TableFilterFieldCache.class);
        when(localCache.get(eq(SalesTableKeys.ORDER), any())).thenReturn(List.of(
            cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO.builder()
                .tableKey(SalesTableKeys.ORDER).fieldKey("billType").fieldName("单据类型")
                .valueKind(FilterValueKind.OPTION.name()).valueSource(FilterOptionType.NONE.name())
                .allowedOperators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
                .basicBarWidth(1).basicBarMaxWidth(2).filterActive(1)
                .submitTarget(FilterSubmitTarget.FILTER.name()).build(),
            cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO.builder()
                .tableKey(SalesTableKeys.ORDER).fieldKey("billNo").fieldName("单据号")
                .valueKind(FilterValueKind.TEXT.name()).valueSource(FilterOptionType.NONE.name())
                .allowedOperators(List.of(FilterOperator.EQ)).defaultOperator(FilterOperator.EQ)
                .basicBarWidth(1).basicBarMaxWidth(2).filterActive(1)
                .submitTarget(FilterSubmitTarget.FILTER.name()).build()));
        FieldPermissionAuthorizer authorizer = resourceCode -> Map.of(
            "billType", FieldPermissionLevel.HIDDEN,
            "ext.secret_cost", FieldPermissionLevel.HIDDEN);
        FieldPermissionRegistry orderRegistry = new FieldPermissionRegistry(List.of(SalesOrderVO.class));
        SysCustomFieldDefRepository localDefs = mock(SysCustomFieldDefRepository.class);
        SysCustomFieldDef visibleDef = customDef("project_no", "项目编号", CustomFieldType.TEXT);
        SysCustomFieldDef hiddenDef = customDef("secret_cost", "采购成本", CustomFieldType.DECIMAL);
        hiddenDef.setPermissionControlled(true);
        when(localDefs.findEnabledByEntityCode(SalesDataResources.ORDER)).thenReturn(List.of(visibleDef, hiddenDef));
        FieldPermissionCatalog localCatalog = new FieldPermissionCatalog(orderRegistry, entityRegistry, localDefs);
        SysTableFilterFieldService permissionAware = new SysTableFilterFieldService(
            entityRegistry,
            orderRegistry,
            localRegistry,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            mock(SysTableFilterFieldRepository.class),
            mock(SysTableFilterFieldAssembler.class, RETURNS_MOCKS),
            mock(SysDictApi.class),
            authorizer,
            localCatalog,
            localCache);

        assertThat(permissionAware.listCompilableFields(SalesTableKeys.ORDER))
            .containsOnlyKeys("billNo", "ext.project_no");
    }

    @Test
    void rejectsDisabledOrUnfilterableCustomFieldAndMaliciousFieldKey() {
        // 仓储只返回已启用字段，停用或 filterable=false 字段不在白名单内
        when(customFieldRepository.findEnabledByEntityCode(SalesDataResources.ORDER)).thenReturn(List.of());

        FilterExpression.Group disabledGroup = new FilterExpression.Group();
        disabledGroup.setLogic(FilterExpression.Logic.AND);
        disabledGroup.setChildren(List.of(rule("ext.hidden_note", FilterOperator.EQ, "x")));

        assertThatThrownBy(() -> compiler.openSession(SalesTableKeys.ORDER).compileFilter(disabledGroup))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("table.filter.rule.field.not-open");

        // 即使伪造的字段提供者放行非法 fieldKey，编译器自身白名单正则依然二次拦截
        FilterFieldDefinition maliciousSpec = FilterFieldDefinition.builder()
            .fieldKey("ext.bad'; DROP TABLE sls_order;--")
            .fieldName("恶意字段")
            .source(FilterFieldSource.RESULT_FIELD)
            .valueKind(FilterValueKind.TEXT)
            .scalarType(FilterScalarType.TEXT)
            .operators(List.of(FilterOperator.EQ))
            .defaultOperator(FilterOperator.EQ)
            .optionType(FilterOptionType.NONE)
            .submitTarget(FilterSubmitTarget.FILTER)
            .advancedFilterable(true)
            .build();
        EffectiveFilterField maliciousField = EffectiveFilterField.builder()
            .spec(maliciousSpec)
            .operators(List.of(FilterOperator.EQ))
            .submitTarget(FilterSubmitTarget.FILTER)
            .queryRequired(false)
            .build();
        @SuppressWarnings("unchecked")
        ObjectProvider<TableFilterLimitProvider> limits = mock(ObjectProvider.class);
        TableFilterCompiler strictCompiler = new TableFilterCompiler(
            tableRegistry, placeholder, limits, _ -> Map.of(maliciousSpec.fieldKey(), maliciousField));

        FilterExpression.Group maliciousGroup = new FilterExpression.Group();
        maliciousGroup.setLogic(FilterExpression.Logic.AND);
        maliciousGroup.setChildren(List.of(rule(maliciousSpec.fieldKey(), FilterOperator.EQ, "x")));

        assertThatThrownBy(() -> strictCompiler.openSession(SalesTableKeys.ORDER).compileFilter(maliciousGroup))
            .isInstanceOf(BizException.class)
            .extracting(ex -> ((BizException) ex).getMessageKey())
            .isEqualTo("table.filter.rule.field.not-open");
    }

    private static SysCustomFieldDef customDef(String fieldKey, String label, CustomFieldType type) {
        SysCustomFieldDef def = new SysCustomFieldDef();
        def.setEntityCode(SalesDataResources.ORDER);
        def.setFieldKey(fieldKey);
        def.setLabel(label);
        def.setFieldType(type);
        def.setFilterable(true);
        def.setStatus(CommonStatus.ENABLED.getCode());
        return def;
    }

    private static FilterExpression.Rule rule(String fieldKey, FilterOperator operator, Object value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey(fieldKey);
        rule.setOperator(operator);
        rule.setValue(value);
        return rule;
    }
}
