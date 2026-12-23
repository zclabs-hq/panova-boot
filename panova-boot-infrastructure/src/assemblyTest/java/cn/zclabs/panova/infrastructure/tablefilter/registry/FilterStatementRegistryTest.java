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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.dev33.satoken.annotation.SaMode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证首次配对检查整个表格字段目录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-14
 */
class FilterStatementRegistryTest {

    /** 表格目录 */
    private FilterableTableRegistry tables;

    /** SQL 注册表 */
    private FilterStatementRegistry statements;

    @BeforeEach
    void setUp() {
        tables = mock(FilterableTableRegistry.class);
        statements = new FilterStatementRegistry(null, tables);
        when(tables.require("demo.order")).thenReturn(table());
    }

    @Test
    void rejectsMissingFieldBeforeAnyRequestedRule() {
        FilterStatement statement = statement(Map.of("status", "o.status"), Set.of(), true);
        ReflectionTestUtils.setField(statements, "statements", Map.of("demo.page", statement));
        assertThrows(BizException.class, () -> statements.pair("demo.order", "demo.page"));
    }

    @Test
    void rejectsAmbiguousFieldAndMissingSorting() {
        FilterStatement ambiguous = statement(Map.of("status", "o.status"), Set.of("amount"), true);
        ReflectionTestUtils.setField(statements, "statements", Map.of("demo.page", ambiguous));
        assertThrows(BizException.class, () -> statements.pair("demo.order", "demo.page"));
        FilterStatement noSort = statement(Map.of("status", "o.status", "amount", "o.amount"), Set.of(), false);
        ReflectionTestUtils.setField(statements, "statements", Map.of("demo.page", noSort));
        assertThrows(BizException.class, () -> statements.pair("demo.order", "demo.page"));
    }

    @Test
    void cachesSuccessfulPairButAllowsAnotherStatement() {
        FilterStatement first = statement(Map.of("status", "o.status", "amount", "o.amount"), Set.of(), true);
        FilterStatement second = statement(Map.of("status", "x.status", "amount", "x.amount"), Set.of(), true);
        ReflectionTestUtils.setField(statements, "statements", Map.of("demo.page", first, "demo.export", second));
        assertSame(first, statements.pair("demo.order", "demo.page"));
        assertSame(first, statements.pair("demo.order", "demo.page"));
        assertSame(second, statements.pair("demo.order", "demo.export"));
        verify(tables, times(2)).require("demo.order");
    }

    /**
     * 测试用表格目录包含两个筛选字段和一个查询参数
     *
     * @return {@link FilterableTableDefinition} 表格定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    private static FilterableTableDefinition table() {
        return new FilterableTableDefinition("demo.order", "订单", WorkspaceType.TENANT,
            List.of("order:page"), SaMode.AND, Object.class,
            Object.class, true, List.of(field("status", FilterSubmitTarget.FILTER),
                field("amount", FilterSubmitTarget.FILTER), field("manual", FilterSubmitTarget.QUERY)));
    }

    /**
     * 构造字段定义
     *
     * @param key 字段标识
     * @param target 提交位置
     * @return {@link FilterFieldDefinition} 字段定义
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    private static FilterFieldDefinition field(String key, FilterSubmitTarget target) {
        return FilterFieldDefinition.builder().fieldKey(key).submitTarget(target).build();
    }

    /**
     * 构造已解析的 SQL
     *
     * @param columns 列映射
     * @param ambiguous 歧义字段
     * @param sort 是否绑定排序
     * @return {@link FilterStatement} SQL 元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-14
     */
    private static FilterStatement statement(Map<String, String> columns, Set<String> ambiguous, boolean sort) {
        return new FilterStatement("demo.page", "biz_order", "o", columns, ambiguous, true, sort);
    }
}
