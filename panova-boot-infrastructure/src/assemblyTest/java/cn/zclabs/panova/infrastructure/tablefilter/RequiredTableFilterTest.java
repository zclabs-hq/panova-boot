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

import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.compile.FilterFieldConfigProvider;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;

import java.io.Serial;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 必备查询不能通过空值、OR 分支或缺少普通参数绕过
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class RequiredTableFilterTest {

    /** 测试表格身份 */
    private static final String TABLE_KEY = "test.required";

    /** 注册表只负责本测试的页面身份 */
    private FilterableTableRegistry registry;

    /** 每次测试配置字段是否为必备查询 */
    private FilterFieldConfigProvider fields;

    /** 被测编译器 */
    private TableFilterCompiler compiler;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        registry = mock(FilterableTableRegistry.class);
        fields = mock(FilterFieldConfigProvider.class);
        ObjectProvider<TableFilterLimitProvider> limits = mock(ObjectProvider.class);
        compiler = new TableFilterCompiler(registry, new FilterFieldPlaceholder(), limits, fields);
        FilterableTableDefinition table = FilterableTableDefinition.builder().tableKey(TABLE_KEY).workspaceType(WorkspaceType.TENANT)
            .queryDtoType(Query.class).fields(List.of()).build();
        when(registry.requireAccessible(TABLE_KEY)).thenReturn(table);
        when(registry.requireAccessibleByQueryType(Query.class)).thenReturn(table);
    }

    @Test
    void requiredFilterRejectsMissingAndBlankValues() {
        configure(true, FilterSubmitTarget.FILTER);
        assertMissing(() -> compiler.openSession(TABLE_KEY).compileFilter(null));
        assertMissing(() -> compiler.openSession(TABLE_KEY).compileFilter(group(rule(" "))));
    }

    @Test
    void requiredFilterRejectsOrAndNestedOnlyRules() {
        configure(true, FilterSubmitTarget.FILTER);
        FilterExpression.Group any = group(rule("active"));
        any.setLogic(FilterExpression.Logic.OR);
        assertMissing(() -> compiler.openSession(TABLE_KEY).compileFilter(any));
        assertMissing(() -> compiler.openSession(TABLE_KEY).compileFilter(group(any)));
    }

    @Test
    void requiredFilterKeepsBoundParameters() {
        configure(true, FilterSubmitTarget.FILTER);
        TableFilterSql sql = compiler.openSession(TABLE_KEY).compileFilter(group(rule("active")));
        assertEquals(Map.of("p0", "active"), sql.getParams());
    }

    @Test
    void optionalFilterStillAllowsEmptyQuery() {
        configure(false, FilterSubmitTarget.FILTER);
        assertEquals("", compiler.openSession(TABLE_KEY).compileFilter(null).getWhere());
    }

    @Test
    void valueLessOperatorIsStillARealCondition() {
        configure(true, FilterSubmitTarget.FILTER);
        FilterExpression.Rule rule = rule(null);
        rule.setOperator(FilterOperator.IS_NULL);
        assertDoesNotThrow(() -> compiler.openSession(TABLE_KEY).compileFilter(group(rule)));
    }

    @Test
    void queryParameterIsCheckedBeforeMetadataIsPassedToStorage() {
        configure(true, FilterSubmitTarget.QUERY);
        Query query = new Query();
        assertMissing(() -> compiler.openSession(query));
        query.setStatus(" ");
        assertMissing(() -> compiler.openSession(query));
        query.setStatus("active");
        assertEquals(TABLE_KEY, compiler.openSession(query).tableKey());
    }

    @Test
    void explicitSessionAlsoChecksQueryParameters() {
        configure(true, FilterSubmitTarget.QUERY);
        assertMissing(() -> compiler.openSession(TABLE_KEY).compile(new Query()));
    }

    @Test
    void queryEntryAlsoChecksRequiredFilter() {
        configure(true, FilterSubmitTarget.FILTER);
        assertMissing(() -> compiler.openSession(new Query()));
        Query query = new Query();
        query.setFilter(group(rule("active")));
        assertEquals(TABLE_KEY, compiler.openSession(query).tableKey());
    }

    @Test
    void oldViewMayOmitNewRequiredFieldsForClientRestoration() {
        configure(true, FilterSubmitTarget.FILTER);
        assertDoesNotThrow(() -> compiler.openSession(TABLE_KEY).validatePersistedFilter(null));
    }

    /**
     * 生成字段配置，不依赖数据库
     *
     * @param required 是否必备
     * @param target 提交位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private void configure(boolean required, FilterSubmitTarget target) {
        FilterFieldDefinition spec = FilterFieldDefinition.builder().fieldKey("status").fieldName("状态")
            .property("status").scalarType(FilterScalarType.TEXT).submitTarget(target).build();
        when(fields.listFields(TABLE_KEY)).thenReturn(Map.of("status", EffectiveFilterField.builder()
            .spec(spec).operators(List.of(FilterOperator.EQ, FilterOperator.IS_NULL)).submitTarget(target)
            .queryRequired(required).build()));
    }

    /**
     * 验证缺失条件返回可识别的业务错误
     *
     * @param action 查询动作
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static void assertMissing(Runnable action) {
        assertEquals("table.filter.required-query.missing", assertThrows(BizException.class, action::run).getMessageKey());
    }

    /**
     * 构造根 AND 分组
     *
     * @param children 子节点
     * @return {@link FilterExpression.Group} 条件分组
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterExpression.Group group(FilterExpression... children) {
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.setChildren(List.of(children));
        return group;
    }

    /**
     * 构造状态条件
     *
     * @param value 条件值
     * @return {@link FilterExpression.Rule} 字段条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static FilterExpression.Rule rule(String value) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("status");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue(value);
        return rule;
    }

    /**
     * 测试用普通查询参数
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    private static class Query extends FilterPageQuery {
        /** 序列化版本 */
        @Serial
        private static final long serialVersionUID = 1L;

        /** 普通请求参数 */
        private String status;

        /**
         * 返回普通查询值
         *
         * @return {@link String} 查询值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-07
         */
        @SuppressWarnings("unused")
        public String getStatus() {
            return status;
        }

        /**
         * 设置普通查询值
         *
         * @param status 查询值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-07
         */
        public void setStatus(String status) {
            this.status = status;
        }
    }
}
