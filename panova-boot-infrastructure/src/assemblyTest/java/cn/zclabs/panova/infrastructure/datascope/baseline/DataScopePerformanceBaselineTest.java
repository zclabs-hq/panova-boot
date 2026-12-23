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

package cn.zclabs.panova.infrastructure.datascope.baseline;

import com.baomidou.mybatisplus.extension.parser.JsqlParserGlobal;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.common.time.TimeZones;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.DataScopeInnerInterceptor;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import net.sf.jsqlparser.parser.CCJSqlParserUtil;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;

import static cn.zclabs.panova.infrastructure.datascope.baseline.DataScopeBaselineStats.ITERATIONS;
import static cn.zclabs.panova.infrastructure.datascope.baseline.DataScopeBaselineStats.MULTI_ROLE;
import static cn.zclabs.panova.infrastructure.datascope.baseline.DataScopeBaselineStats.SINGLE_ROLE;
import static cn.zclabs.panova.infrastructure.datascope.baseline.DataScopeBaselineStats.WARMUP;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.when;

/**
 * 比较数据范围优化前后的解析、编译和子树查询次数，并记录 p50、p95 延迟
 * 耗时只记录，调用次数用于断言
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@Tag("data-scope-baseline")
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataScopePerformanceBaselineTest {

    /**
     * 测试查询使用的物理表名
     */
    private static final String TABLE = "biz_sales_order";

    /**
     * 测试页面在表格查询注册表中的唯一标识
     */
    private static final String TABLE_KEY = "workspace.biz.sales-order";

    /**
     * 测试 SQL 的主表别名
     */
    private static final String ALIAS = "so";

    /**
     * 测试业务表的数据权限列定义
     */
    private static final DataResourceMetadata METADATA
        = DataResourceMetadata.builder()
            .code(TABLE_KEY)
            .labelKey(TABLE_KEY)
            .tableName(TABLE)
            .entityType(OrderDO.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .build();

    @Mock
    private DataResourceRegistry registry;

    @Mock
    private DataScopeRuntimeProvider runtimeProvider;

    @Mock
    private ObjectProvider<TableFilterLimitProvider> limitProvider;

    @Mock
    private MappedStatement mappedStatement;

    /**
     * 测试使用的 MyBatis 配置及语句登记
     */
    private Configuration configuration;

    /**
     * 附带调用计数的授权筛选编译器
     */
    private ResourceFilterCompiler countingFilterCompiler;

    /**
     * 被测数据范围编译器，验证 SQL 条件与参数
     */
    private DataScopeCompiler conditionCompiler;

    /**
     * 被测数据范围拦截器，验证查询与写入 SQL 改写
     */
    private DataScopeInnerInterceptor interceptor;

    /**
     * 部门子树展开次数，用于验证同次编译内的结果复用
     */
    private final DataScopeBaselineStats.Counter expandDeptCalls = new DataScopeBaselineStats.Counter();

    /**
     * 组织子树展开次数，用于验证同次编译内的结果复用
     */
    private final DataScopeBaselineStats.Counter expandOrgCalls = new DataScopeBaselineStats.Counter();

    /**
     * 读取角色授权范围的次数
     */
    private final DataScopeBaselineStats.Counter listAssignmentsCalls = new DataScopeBaselineStats.Counter();

    /**
     * 授权筛选被实际编译的次数
     */
    private final DataScopeBaselineStats.Counter authCompileCalls = new DataScopeBaselineStats.Counter();

    @BeforeEach
    void setUp() {
        configuration = new Configuration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), OrderDO.class);
        when(mappedStatement.getId()).thenReturn("baseline.list");
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);
        when(mappedStatement.getConfiguration()).thenReturn(configuration);
        when(registry.findByTableName(TABLE)).thenReturn(Optional.of(METADATA));
        when(registry.tableNames()).thenReturn(Set.of(TABLE));

        // 计数时仍执行真实的筛选编译，保留生成条件的成本
        when(limitProvider.getIfAvailable()).thenReturn(null);
        ResourceFilterCompiler realFilterCompiler = new ResourceFilterCompiler(limitProvider);
        countingFilterCompiler = spy(realFilterCompiler);
        doAnswer(inv -> {
            authCompileCalls.increment();
            return inv.callRealMethod();
        }).when(countingFilterCompiler).compileResourceCondition(any(), anyString(), any(), any());
        conditionCompiler = new DataScopeCompiler(runtimeProvider, countingFilterCompiler);
        interceptor = new DataScopeInnerInterceptor(registry, conditionCompiler);

        // 部门和组织各用一个计数器，便于识别不同范围类型涉及的展开操作
        when(runtimeProvider.expandDeptIds(any())).thenAnswer(inv -> {
            expandDeptCalls.increment();
            @SuppressWarnings("unchecked")
            var roots = (java.util.Collection<Long>) inv.getArgument(0);
            Set<Long> expanded = new LinkedHashSet<>(roots);
            // 每个根部门补充 5 个下级，模拟只展开部分部门子树
            for (Long root : roots) {
                for (int child = 1; child <= 5; child++) {
                    expanded.add(root * 1000 + child);
                }
            }
            return expanded;
        });
        when(runtimeProvider.expandOrgIds(any(), anyBoolean())).thenAnswer(inv -> {
            expandOrgCalls.increment();
            @SuppressWarnings("unchecked")
            var roots = (java.util.Collection<Long>) inv.getArgument(0);
            return Set.copyOf(roots);
        });

        UserContextHolder.set(new UserContext(7L, "acct", "name", "nick", null,
            List.of(10L), List.of("R"), List.of(100L), 100L, "org",
            List.of(200L), 200L, "deptA", List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void recordsParserCompilerAndTypeLatencyBaselines() {
        DataScopeBaselineStats.Report report = new DataScopeBaselineStats.Report("infrastructure");

        // MATCHED 时原 SQL 只解析一次，新增的权限条件单独计数
        resetCounters();
        stubAssignments(List.of(new DataScopeAssignment(DataScopeType.DEPT, List.of(), null)));
        ParseSnapshot matched = countParses(() -> rewriteOnce(matchedSelectSql()));
        assertEquals(1, matched.statementParses(), "MATCHED 路径应只解析一次原 SQL");
        assertEquals(1, matched.conditionParses(), "MATCHED 路径应 condition parse 一次");
        assertEquals(1, listAssignmentsCalls.get());
        assertEquals(0, authCompileCalls.get());
        report.add("matched_select_single_role_dept", new long[]{matched.elapsedNanos()}, Map.of(
            "statementParse", matched.statementParses(),
            "conditionParse", matched.conditionParses(),
            "listAssignmentsCalls", listAssignmentsCalls.get(),
            "authFilterCompileCalls", authCompileCalls.get(),
            "expandDeptCalls", expandDeptCalls.get(),
            "conditionCompileCalls", 1L));

        // 未登记表按表名排除，拦截器应保留原 SQL 并跳过解析和权限编译
        resetCounters();
        ParseSnapshot other = countParses(() -> {
            BoundSql boundSql = boundSql("SELECT id FROM sys_dict WHERE code = ?", List.of("p1"));
            org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
            interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
            assertEquals("SELECT id FROM sys_dict WHERE code = ?", PluginUtils.mpBoundSql(boundSql).sql());
        });
        assertEquals(0, other.statementParses());
        assertEquals(0, other.conditionParses());
        assertEquals(0, listAssignmentsCalls.get());
        report.add("other_table_skip", new long[]{other.elapsedNanos()}, Map.of(
            "statementParse", other.statementParses(),
            "conditionParse", other.conditionParses(),
            "listAssignmentsCalls", listAssignmentsCalls.get(),
            "authFilterCompileCalls", authCompileCalls.get(),
            "conditionCompileCalls", 0L));

        // 单角色各范围类型的耗时和调用次数作为对照
        reportScenario(report, "type_ALL", List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)),
            expected -> {
                assertEquals(0, expected.authCompile);
                assertEquals(0, expected.expandDept);
            });
        reportScenario(report, "type_NONE", List.of(new DataScopeAssignment(DataScopeType.NONE, List.of(), null)),
            expected -> {
                assertEquals(0, expected.authCompile);
                assertEquals(0, expected.expandDept);
            });
        FilterExpression.Group filter = authFilter("STANDARD");
        reportScenario(report, "type_CUSTOM_FILTER",
            List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter)),
            expected -> {
                assertEquals(1, expected.authCompile);
                assertEquals(0, expected.expandDept);
            });
        reportScenario(report, "type_CUSTOM_DEPT",
            List.of(new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L, 201L), null)),
            expected -> {
                assertEquals(0, expected.authCompile);
                assertEquals(1, expected.expandDept);
            });

        // 多个角色使用同一个部门根节点时，一次编译应只展开一次子树
        reportScenario(report, "single_role_CUSTOM_DEPT",
            IntStream.range(0, SINGLE_ROLE)
                .mapToObj(i -> new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null))
                .toList(),
            expected -> assertEquals(SINGLE_ROLE, expected.expandDept));
        reportScenario(report, "multi_role_CUSTOM_DEPT_same_roots",
            IntStream.range(0, MULTI_ROLE)
                .mapToObj(i -> new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null))
                .toList(),
            expected -> assertEquals(1, expected.expandDept,
                "同一次编译中，相同 CUSTOM_DEPT 根应只调用一次 expandDeptIds"));

        // 多个角色的筛选条件相同时，一次编译只生成一次资源条件
        reportScenario(report, "multi_role_CUSTOM_FILTER_same_filter",
            IntStream.range(0, MULTI_ROLE)
                .mapToObj(i -> new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter))
                .toList(),
            expected -> assertEquals(1, expected.authCompile,
                "同一次编译中，相同筛选条件应只编译一次"));

        // 单独测量编译器在单角色和多角色下的 p50、p95 耗时，排除拦截器解析 SQL 的开销
        measureCompilerLatency(report, "compiler_only_single_CUSTOM_DEPT",
            IntStream.range(0, SINGLE_ROLE)
                .mapToObj(i -> new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null))
                .toList());
        measureCompilerLatency(report, "compiler_only_multi_CUSTOM_DEPT",
            IntStream.range(0, MULTI_ROLE)
                .mapToObj(i -> new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null))
                .toList());

        report.print();
    }

    private void reportScenario(DataScopeBaselineStats.Report report, String label,
                                List<DataScopeAssignment> assignments, CountAsserter asserter) {
        // 先记录一次改写的调用量，避免与预热和采样次数混算
        resetCounters();
        stubAssignments(assignments);
        ParseSnapshot once = countParses(() -> rewriteOnce(matchedSelectSql()));
        ExpectedCounts expected = new ExpectedCounts(authCompileCalls.get(), expandDeptCalls.get());
        asserter.assertCounts(expected);
        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("statementParse", once.statementParses());
        counts.put("conditionParse", once.conditionParses());
        counts.put("listAssignmentsCalls", listAssignmentsCalls.get());
        counts.put("authFilterCompileCalls", authCompileCalls.get());
        counts.put("expandDeptCalls", expandDeptCalls.get());
        counts.put("expandOrgCalls", expandOrgCalls.get());
        counts.put("roleCount", (long) assignments.size());
        counts.put("conditionCompileCalls", 1L);

        resetCounters();
        stubAssignments(assignments);
        long[] latency = DataScopeBaselineStats.measure(WARMUP, ITERATIONS, () -> rewriteOnce(matchedSelectSql()));
        report.add(label, latency, counts);
        assertEquals(1, once.statementParses(), "MATCHED Statement parse 应为 1");
        assertEquals(1, once.conditionParses());
        assertEquals(ITERATIONS, latency.length);
    }

    private void measureCompilerLatency(DataScopeBaselineStats.Report report, String label,
                                        List<DataScopeAssignment> assignments) {
        resetCounters();
        stubAssignments(assignments);
        long[] latency = DataScopeBaselineStats.measure(WARMUP, ITERATIONS, () ->
            compileOnce());
        resetCounters();
        stubAssignments(assignments);
        compileOnce();
        report.add(label, latency, Map.of(
            "authFilterCompileCalls", authCompileCalls.get(),
            "expandDeptCalls", expandDeptCalls.get(),
            "listAssignmentsCalls", listAssignmentsCalls.get(),
            "roleCount", (long) assignments.size(),
            "conditionCompileCalls", 1L,
            "statementParse", 0L,
            "conditionParse", 0L));
    }

    private void compileOnce() {
        conditionCompiler.beginStatement();
        conditionCompiler.compile(METADATA, DataScopeAction.READ, ALIAS);
        conditionCompiler.drainParameters();
    }

    private void stubAssignments(List<DataScopeAssignment> assignments) {
        // 用 doAnswer 设置模拟行为，避免配置时执行一次方法而误增计数
        doAnswer(inv -> {
            listAssignmentsCalls.increment();
            return assignments;
        }).when(runtimeProvider).listAssignments(any(), any());
    }

    private void resetCounters() {
        expandDeptCalls.reset();
        expandOrgCalls.reset();
        listAssignmentsCalls.reset();
        authCompileCalls.reset();
    }

    private void rewriteOnce(String sql) {
        BoundSql boundSql = boundSql(sql, List.of("p1"));
        org.junit.jupiter.api.Assertions.assertDoesNotThrow(() ->
            interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
    }

    private static String matchedSelectSql() {
        return "SELECT so.id FROM " + TABLE + " " + ALIAS + " WHERE so.status = ?";
    }

    private ParseSnapshot countParses(Runnable action) {
        AtomicInteger statement = new AtomicInteger();
        AtomicInteger condition = new AtomicInteger();
        long start = System.nanoTime();
        // 只替换单参数重载以统计次数，回调改用未替换的重载执行解析，避免再次进入自身
        try (MockedStatic<JsqlParserGlobal> global = mockStatic(JsqlParserGlobal.class, CALLS_REAL_METHODS);
             MockedStatic<CCJSqlParserUtil> mocked = mockStatic(CCJSqlParserUtil.class, CALLS_REAL_METHODS)) {
            global.when(() -> JsqlParserGlobal.parse(anyString())).thenAnswer(inv -> {
                statement.incrementAndGet();
                String sql = inv.getArgument(0);
                return CCJSqlParserUtil.parse(sql, parser -> {
                });
            });
            mocked.when(() -> CCJSqlParserUtil.parseCondExpression(anyString())).thenAnswer(inv -> {
                condition.incrementAndGet();
                String sql = inv.getArgument(0);
                return CCJSqlParserUtil.parseCondExpression(sql, false);
            });
            action.run();
        }
        return new ParseSnapshot(statement.get(), condition.get(), System.nanoTime() - start);
    }

    private BoundSql boundSql(String sql, List<String> properties) {
        List<ParameterMapping> mappings = new ArrayList<>();
        for (String property : properties) {
            mappings.add(new ParameterMapping.Builder(configuration, property, Object.class).build());
        }
        return new BoundSql(configuration, sql, mappings, Map.of());
    }

    private static FilterExpression.Group authFilter(String billType) {
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue(billType);
        FilterExpression.Group group = new FilterExpression.Group();
        group.setLogic(FilterExpression.Logic.AND);
        group.getChildren().add(rule);
        return group;
    }

    /**
     * 一次基线执行中的 SQL 解析次数与耗时
     *
     * @param statementParses 完整 SQL 语句解析次数
     * @param conditionParses 独立条件表达式解析次数
     * @param elapsedNanos    本次执行耗时，单位为纳秒
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private record ParseSnapshot(long statementParses, long conditionParses, long elapsedNanos) {
    }

    /**
     * 当前基线场景预期的授权操作次数
     *
     * @param authCompile 授权筛选编译次数
     * @param expandDept  部门子树展开次数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private record ExpectedCounts(long authCompile, long expandDept) {
    }

    @FunctionalInterface
    private interface CountAsserter {
        void assertCounts(ExpectedCounts expected);
    }

    @TableName("biz_sales_order")
    private static class OrderDO {
        /** 主键 */
        @TableId
        private Long id;
        /** 授权筛选字段 */
        @TableField("bill_type")
        private String billType;
    }
}
