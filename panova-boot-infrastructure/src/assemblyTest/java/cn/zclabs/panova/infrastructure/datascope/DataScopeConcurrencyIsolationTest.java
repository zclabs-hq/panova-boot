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

package cn.zclabs.panova.infrastructure.datascope;

import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeSqlParser;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import cn.zclabs.panova.common.time.TimeZones;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.beans.factory.ObjectProvider;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

/**
 * 固定运行 100 个并发任务，确认不同请求不会共用 SQL 解析结果、筛选条件或参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class DataScopeConcurrencyIsolationTest {

    /**
     * 并发验证提交的任务数量
     */
    private static final int TASKS = 100;

    /**
     * 测试查询使用的物理表名
     */
    private static final String TABLE = "biz_sales_order";

    /**
     * 测试页面在表格查询注册表中的唯一标识
     */
    private static final String TABLE_KEY = "workspace.biz.sales-order";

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
     * 被测数据范围拦截器，验证查询与写入 SQL 改写
     */
    private DataScopeInnerInterceptor interceptor;

    @BeforeEach
    void setUp() {
        configuration = new Configuration();
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, "test"), OrderDO.class);
        when(mappedStatement.getId()).thenReturn("concurrency.list");
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);
        when(mappedStatement.getConfiguration()).thenReturn(configuration);
        when(registry.findByTableName(TABLE)).thenReturn(Optional.of(METADATA));
        when(registry.tableNames()).thenReturn(Set.of(TABLE));
        when(limitProvider.getIfAvailable()).thenReturn(null);
        ResourceFilterCompiler filterCompiler = new ResourceFilterCompiler(limitProvider);
        DataScopeCompiler predicateCompiler = new DataScopeCompiler(runtimeProvider, filterCompiler);
        interceptor = new DataScopeInnerInterceptor(registry, predicateCompiler);
        when(runtimeProvider.expandDeptIds(any()))
            .thenAnswer(inv -> Set.copyOf(inv.getArgument(0)));
        // 每个任务使用独立用户，授权条件从当前线程身份生成
        when(runtimeProvider.listAssignments(any(), any())).thenAnswer(inv -> {
            long userId = UserContextHolder.require().userId();
            String billType = "BT-" + (userId - 1000L);
            return List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), authFilter(billType)));
        });
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void concurrentRewriteKeepsAliasFilterAndParamsIsolated() throws Exception {
        // 各任务统一放行，按任务编号生成不同的筛选值以检测并发改写时的参数混用
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<RewriteSnapshot>> futures = new ArrayList<>();
        for (int index = 0; index < TASKS; index++) {
            int task = index;
            futures.add(pool.submit(() -> {
                start.await(30, TimeUnit.SECONDS);
                String alias = "a" + (task % 7);
                String billType = "BT-" + task;
                Long userId = 1000L + task;
                UserContextHolder.set(new UserContext(userId, "acct", "name", "nick", null,
                    List.of(10L), List.of("R"), List.of(100L), 100L, "org",
                    List.of(200L), 200L, "deptA", List.of(),
                    List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
                DataScopeContextHolder.set(DataScopeContext.scoped());

                BoundSql boundSql = boundSql(
                    "SELECT " + alias + ".id FROM " + TABLE + " " + alias + " WHERE " + alias + ".status = ?",
                    List.of("status"));
                String originalSql = boundSql.getSql();
                interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
                String rewritten = PluginUtils.mpBoundSql(boundSql).sql();
                List<Object> dataScopeParams = dataScopeAdditionalParams(boundSql);

                UserContextHolder.clear();
                DataScopeContextHolder.clear();
                return new RewriteSnapshot(task, alias, billType, originalSql, rewritten, dataScopeParams);
            }));
        }

        start.countDown();
        Map<Integer, RewriteSnapshot> results = new ConcurrentHashMap<>();
        for (Future<RewriteSnapshot> future : futures) {
            RewriteSnapshot snapshot = future.get(60, TimeUnit.SECONDS);
            results.put(snapshot.task(), snapshot);
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(TASKS, results.size());

        // 表别名可能重复，筛选参数仍须属于各自的任务
        for (int task = 0; task < TASKS; task++) {
            RewriteSnapshot snapshot = results.get(task);
            assertTrue(snapshot.rewrittenSql().contains(snapshot.alias() + "."),
                "alias must stay with task " + task);
            assertTrue(snapshot.rewrittenSql().contains("?"));
            assertFalse(snapshot.rewrittenSql().equals(snapshot.originalSql()));
            assertTrue(snapshot.dataScopeParams().contains(snapshot.billType()),
                "billType param must match task " + task + ", params=" + snapshot.dataScopeParams());
            for (int other = 0; other < TASKS; other++) {
                if (other == task) {
                    continue;
                }
                RewriteSnapshot peer = results.get(other);
                assertFalse(snapshot.dataScopeParams().contains(peer.billType()),
                    "task " + task + " must not carry peer billType " + peer.billType());
            }
        }
    }

    @Test
    void concurrentParseYieldsIndependentAstInstances() throws Exception {
        // 各任务查询同一张表并使用不同别名，用于检查并发解析是否共享可变状态
        ExecutorService pool = Executors.newFixedThreadPool(16);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<DataScopeSqlParser.Result>> futures = new ArrayList<>();
        for (int index = 0; index < TASKS; index++) {
            int task = index;
            futures.add(pool.submit(() -> {
                start.await(30, TimeUnit.SECONDS);
                String alias = "t" + task;
                return DataScopeSqlParser.parse(
                    "SELECT " + alias + ".id FROM " + TABLE + " " + alias, TABLE);
            }));
        }

        start.countDown();
        List<DataScopeSqlParser.Result> results = new ArrayList<>();
        for (Future<DataScopeSqlParser.Result> future : futures) {
            results.add(future.get(60, TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        assertEquals(TASKS, results.size());

        // 语法树可能被后续改写，因此还要检查相邻结果持有不同的实例
        for (int index = 0; index < TASKS; index++) {
            DataScopeSqlParser.Result result = results.get(index);
            assertEquals(DataScopeSqlParser.Outcome.MATCHED, result.outcome());
            assertEquals("t" + index, result.alias());
            assertTrue(result.statement() != null);
            for (int other = index + 1; other < Math.min(index + 3, TASKS); other++) {
                assertNotSame(result.statement(), results.get(other).statement());
            }
        }
    }

    private BoundSql boundSql(String sql, List<String> properties) {
        List<ParameterMapping> mappings = new ArrayList<>();
        for (String property : properties) {
            mappings.add(new ParameterMapping.Builder(configuration, property, Object.class).build());
        }
        return new BoundSql(configuration, sql, mappings, Map.of());
    }

    private static List<Object> dataScopeAdditionalParams(BoundSql boundSql) {
        List<Object> values = new ArrayList<>();
        for (ParameterMapping mapping : boundSql.getParameterMappings()) {
            String name = mapping.getProperty();
            if (name != null && name.startsWith("__dataScope_") && boundSql.hasAdditionalParameter(name)) {
                values.add(boundSql.getAdditionalParameter(name));
            }
        }
        return values;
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
     * 单个并发任务的 SQL 改写结果
     *
     * @param task            并发任务编号
     * @param alias           该任务使用的主表别名
     * @param billType        该任务的业务筛选值
     * @param originalSql     改写前的 SQL
     * @param rewrittenSql    追加数据范围后的 SQL
     * @param dataScopeParams 该任务独立绑定的数据范围参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private record RewriteSnapshot(int task, String alias, String billType, String originalSql, String rewrittenSql,
                                   List<Object> dataScopeParams) {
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
