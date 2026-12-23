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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatement;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import org.apache.ibatis.binding.MapperMethod;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 验证字段替换和 SQL 参数边界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-14
 */
class FilterColumnInnerInterceptorTest {

    /** 本进程字段标记 */
    private FilterFieldPlaceholder placeholder;

    /** SQL 配对注册表 */
    private FilterStatementRegistry registry;

    /** 被测拦截器 */
    private FilterColumnInnerInterceptor interceptor;

    /** 查询语句 */
    private MappedStatement statement;

    /** MyBatis 配置 */
    private Configuration configuration;

    @BeforeEach
    void setUp() {
        placeholder = new FilterFieldPlaceholder();
        registry = mock(FilterStatementRegistry.class);
        interceptor = new FilterColumnInnerInterceptor(registry, placeholder);
        statement = mock(MappedStatement.class);
        configuration = new Configuration();
        when(statement.getId()).thenReturn("demo.selectPage");
        when(statement.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);
        when(registry.pair("workspace.demo.order", "demo.selectPage"))
            .thenReturn(new FilterStatement("demo.selectPage", "biz_order", "o",
                Map.of("status", "o.status", "amount", "o.amount"), Set.of(), true, true));
    }

    @Test
    void replacesOnlyExecutableFieldMarkers() {
        String marker = placeholder.field("status");
        String sql = "SELECT o.id FROM biz_order o WHERE " + marker + " = ? AND remark = '" + marker + "'";
        BoundSql bound = boundSql(sql, List.of("status"));
        assertThrows(BizException.class, () -> run(named(), bound));
        assertEquals(sql, bound.getSql());
        BoundSql clean = boundSql("SELECT o.id FROM biz_order o WHERE " + marker + " = ?", List.of("status"));
        run(named(), clean);
        assertEquals("SELECT o.id FROM biz_order o WHERE o.status = ?", clean.getSql());
    }

    @Test
    void checksEmptyFilterAndRejectsMissingIdentity() {
        BoundSql bound = boundSql("SELECT o.id FROM biz_order o", List.of());
        run(named(), bound);
        assertEquals("SELECT o.id FROM biz_order o", bound.getSql());
        assertThrows(BizException.class, () -> run(Map.of("filterSql", TableFilterSql.empty(null)), bound));
    }

    @Test
    void ignoresOrdinaryMyBatisParamMapWithoutFilterSql() {
        MapperMethod.ParamMap<Object> ordinary = new MapperMethod.ParamMap<>();
        ordinary.put("query", new Object());
        BoundSql bound = boundSql("SELECT 1", List.of());
        run(ordinary, bound);
        assertEquals("SELECT 1", bound.getSql());
    }

    @Test
    void rejectsForeignMarkerAndParameterMismatch() {
        String foreign = FilterFieldPlaceholder.PREFIX + "1234567890abcdef_status__";
        BoundSql foreignBound = boundSql("SELECT " + foreign + " FROM biz_order o", List.of());
        assertThrows(BizException.class, () -> run(named(), foreignBound));
        String sql = "SELECT o.id FROM biz_order o WHERE " + placeholder.field("status") + " = ?";
        BoundSql mismatch = boundSql(sql, List.of());
        assertThrows(BizException.class, () -> run(named(), mismatch));
        assertEquals(sql, mismatch.getSql());
    }

    @Test
    void rejectsMarkerInsideLongerIdentifier() {
        String sql = "SELECT prefix" + placeholder.field("status") + " FROM biz_order o";
        BoundSql bound = boundSql(sql, List.of());
        assertThrows(BizException.class, () -> run(named(), bound));
        assertEquals(sql, bound.getSql());
    }

    /**
     * 生成带表格身份的 Mapper 参数
     *
     * @return {@link Map} 参数映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    private static Map<String, Object> named() {
        return Map.of("filterSql", TableFilterSql.empty("workspace.demo.order"));
    }

    /**
     * 执行拦截器
     *
     * @param parameters Mapper 参数
     * @param bound SQL 绑定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    private void run(Object parameters, BoundSql bound) {
        interceptor.beforeQuery(null, statement, parameters, null, null, bound);
    }

    /**
     * 构造不访问数据库的 BoundSql
     *
     * @param sql SQL
     * @param names 参数名称
     * @return {@link BoundSql} SQL 绑定
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    private BoundSql boundSql(String sql, List<String> names) {
        List<ParameterMapping> mappings = new ArrayList<>();
        for (String name : names) {
            mappings.add(new ParameterMapping.Builder(configuration, name, Object.class).build());
        }
        return new BoundSql(configuration, sql, mappings, null);
    }
}
