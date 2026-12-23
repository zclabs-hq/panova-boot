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

package cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.TenantLineInnerInterceptor;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.datascope.DataScopeInnerInterceptor;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantLineScopeHandler;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.modules.sales.application.assembler.SalesOrderAssembler;
import cn.zclabs.panova.modules.sales.application.dto.order.SalesOrderQueryDTO;
import cn.zclabs.panova.modules.sales.controller.vo.order.SalesOrderVO;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject.SalesOrderDO;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.mapper.SalesOrderMapper;
import cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.SalesOrderRepositoryImpl;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.apache.ibatis.builder.xml.XMLMapperBuilder;
import org.apache.ibatis.executor.Executor;
import org.apache.ibatis.io.Resources;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.session.ResultHandler;
import org.apache.ibatis.session.RowBounds;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.InputStream;
import java.sql.Connection;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.stream.IntStream;

import static cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline.SalesPageBaselineStats.DEPT_COUNT;
import static cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline.SalesPageBaselineStats.ITERATIONS;
import static cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline.SalesPageBaselineStats.MULTI_ROLE;
import static cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline.SalesPageBaselineStats.ORDER_COUNT;
import static cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline.SalesPageBaselineStats.ORG_COUNT;
import static cn.zclabs.panova.modules.sales.infrastructure.persistence.repository.baseline.SalesPageBaselineStats.WARMUP;
import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 在 H2 中统计销售订单分页的 SQL 次数，不含菜单授权及真实权限范围查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-06
 */
@Tag("data-scope-baseline")
class SalesOrderDataScopePagePerformanceBaselineTest {

    /**
     * 输出性能基线结果的日志入口
     */
    private static final Logger log = LoggerFactory.getLogger(SalesOrderDataScopePagePerformanceBaselineTest.class);

    /**
     * 测试业务表的数据权限列定义
     */
    private static final DataResourceMetadata METADATA
        = DataResourceMetadata.builder()
            .code("workspace.sales.order")
            .labelKey("workspace.sales.order")
            .tableName("sls_order")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .build();

    /**
     * 通过测试 Mapper 执行销售订单查询的仓储实现
     */
    private SalesOrderRepositoryImpl repository;

    /**
     * 执行 Mapper 集成测试的 SQL 会话
     */
    private SqlSession sqlSession;

    /**
     * 采集最终执行 SQL，用于核对权限条件
     */
    private SqlCaptureInner sqlCapture;

    /**
     * 采集拦截器链起点的 SQL，用于与改写结果比较
     */
    private SqlCaptureInner headSqlCapture;

    /**
     * 读取角色授权范围的次数
     */
    private final SalesPageBaselineStats.Counter listAssignmentsCalls = new SalesPageBaselineStats.Counter();

    /**
     * 部门子树展开次数，用于验证同次编译内的结果复用
     */
    private final SalesPageBaselineStats.Counter expandDeptCalls = new SalesPageBaselineStats.Counter();

    /**
     * 组织子树展开次数，用于验证同次编译内的结果复用
     */
    private final SalesPageBaselineStats.Counter expandOrgCalls = new SalesPageBaselineStats.Counter();

    /**
     * 拼出全部订单行的 VALUES 片段
     *
     * @return {@link String} 逗号分隔的 VALUES 片段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private static String orderInsertValues() {
        StringBuilder inserts = new StringBuilder();
        for (int index = 1; index <= ORDER_COUNT; index++) {
            long orgId = 1L + (index % ORG_COUNT);
            long deptId = 200L + (index % Math.min(DEPT_COUNT, 50));
            if (index > 1) {
                inserts.append(',');
            }
            inserts.append("(%d,%d,%d,'B-%d','STANDARD',%d,1,TIMESTAMP '2026-01-01 10:00:00',7,0)"
                .formatted(index, orgId, deptId, index, index));
        }
        return inserts.toString();
    }

    /**
     * 表格筛选实际编译次数
     */
    private final SalesPageBaselineStats.Counter tableFilterCompileCalls = new SalesPageBaselineStats.Counter();

    @BeforeEach
    void setUp() throws Exception {
        JdbcDataSource dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:sls_baseline_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE sls_order (
                    id BIGINT PRIMARY KEY,
                    org_id BIGINT NOT NULL,
                    dept_id BIGINT NOT NULL,
                    bill_no VARCHAR(64) NOT NULL,
                    bill_type VARCHAR(32) NOT NULL,
                    amount DECIMAL(18,2),
                    remark VARCHAR(128),
                    status VARCHAR(16) NOT NULL DEFAULT 'DRAFT',
                    approval_submitted BOOLEAN DEFAULT FALSE,
                    ext_fields VARCHAR(4000) NOT NULL DEFAULT '{}',
                    tenant_id BIGINT NOT NULL,
                    created_at TIMESTAMP,
                    created_by BIGINT,
                    created_by_name VARCHAR(64),
                    updated_at TIMESTAMP,
                    updated_by BIGINT,
                    updated_by_name VARCHAR(64),
                    version INT NOT NULL DEFAULT 0,
                    deleted SMALLINT NOT NULL DEFAULT 0
                )
                """);
            statement.execute("""
                INSERT INTO sls_order
                (id, org_id, dept_id, bill_no, bill_type, amount, tenant_id, created_at, created_by, deleted)
                VALUES %s
                """.formatted(orderInsertValues()));
        }

        DataResourceRegistry registry = mock(DataResourceRegistry.class);
        when(registry.findByTableName("sls_order")).thenReturn(Optional.of(METADATA));
        when(registry.tableNames()).thenReturn(Set.of("sls_order"));

        DataScopeRuntimeProvider runtime = mock(DataScopeRuntimeProvider.class);
        when(runtime.listAssignments(any(), any())).thenAnswer(_ -> {
            listAssignmentsCalls.increment();
            return IntStream.range(0, MULTI_ROLE)
                .mapToObj(_ -> new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null))
                .toList();
        });
        when(runtime.expandDeptIds(any())).thenAnswer(inv -> {
            expandDeptCalls.increment();
            @SuppressWarnings("unchecked")
            var roots = (java.util.Collection<Long>) inv.getArgument(0);
            return Set.copyOf(roots);
        });
        when(runtime.expandOrgIds(any(), anyBoolean())).thenAnswer(inv -> {
            expandOrgCalls.increment();
            @SuppressWarnings("unchecked")
            var roots = (java.util.Collection<Long>) inv.getArgument(0);
            return Set.copyOf(roots);
        });

        DataScopeCompiler compiler
            = new DataScopeCompiler(runtime, mock(ResourceFilterCompiler.class));
        sqlCapture = new SqlCaptureInner();
        headSqlCapture = new SqlCaptureInner();
        MybatisPlusInterceptor mp = new MybatisPlusInterceptor();
        // 在拦截器链开头统计调用次数，观察分页是否另发 COUNT；在链末尾记录最终 SQL
        mp.addInnerInterceptor(headSqlCapture);
        mp.addInnerInterceptor(new TenantLineInnerInterceptor(new TenantLineScopeHandler(new TenantIgnoreTableRegistry(List.of()))));
        mp.addInnerInterceptor(new DataScopeInnerInterceptor(registry, compiler));
        mp.addInnerInterceptor(new PaginationInnerInterceptor(DbType.H2));
        mp.addInnerInterceptor(sqlCapture);

        MybatisConfiguration configuration = new MybatisConfiguration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addInterceptor(mp);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(configuration, ""), SalesOrderDO.class);
        try (InputStream mapperXml = Resources.getResourceAsStream("mapper/sales/SalesOrderMapper.xml")) {
            new XMLMapperBuilder(mapperXml, configuration, "mapper/sales/SalesOrderMapper.xml",
                configuration.getSqlFragments()).parse();
        }
        configuration.addMapper(SalesOrderMapper.class);
        SqlSessionFactory sqlSessionFactory = new SqlSessionFactoryBuilder().build(configuration);
        sqlSession = sqlSessionFactory.openSession(true);
        SalesOrderMapper mapper = sqlSession.getMapper(SalesOrderMapper.class);

        TableFilterCompiler engine = mock(TableFilterCompiler.class);
        when(engine.compile(any())).thenAnswer(_ -> {
            tableFilterCompileCalls.increment();
            return TableFilterSql.compiled(SalesTableKeys.ORDER, "", Map.of(), "so.created_at DESC");
        });

        SalesOrderAssembler assembler = mock(SalesOrderAssembler.class);
        when(assembler.toVO(any(SalesOrderDO.class))).thenAnswer(inv -> {
            SalesOrderDO row = inv.getArgument(0);
            SalesOrderVO vo = new SalesOrderVO();
            vo.setId(row.getId());
            vo.setOrgId(row.getOrgId());
            vo.setDeptId(row.getDeptId());
            vo.setBillNo(row.getBillNo());
            return vo;
        });

        repository = new SalesOrderRepositoryImpl(mapper, assembler, engine);

        WorkspaceTestSupport.bindUser(new UserContext(7L, "acct", "name", null, null,
            List.of(10L), List.of("R1", "R2", "R3"), List.of(10L), 10L, "org",
            List.of(200L), 200L, "dept", List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(1L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }

    @AfterEach
    void tearDown() {
        if (sqlSession != null) {
            sqlSession.close();
        }
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void exportQueriesKeepTenantAndReadScope() {
        SalesOrderQueryDTO query = new SalesOrderQueryDTO();
        long total = repository.findPage(query).total();
        sqlCapture.clear();

        assertThat(repository.countMatching(query)).isEqualTo(total).isPositive();
        assertThat(repository.findMatchingIds(query, 3)).hasSize(3);
        assertThat(sqlCapture.snapshots()).hasSize(2).allSatisfy(sql ->
            assertThat(sql.toLowerCase(Locale.ROOT)).contains("tenant_id = 1", "dept_id"));

        WorkspaceTestSupport.enter(2L);
        assertThat(repository.countMatching(query)).isZero();
        assertThat(repository.findMatchingIds(query, 3)).isEmpty();
    }

    @Test
    void recordsSalesOrderPageSqlClassificationBaseline() {
        SalesPageBaselineStats.Report report = new SalesPageBaselineStats.Report("sales-core-page-sql");
        SalesOrderQueryDTO query = new SalesOrderQueryDTO();
        query.setPageNo(1);
        query.setPageSize(20);

        resetCounters();
        sqlCapture.clear();
        headSqlCapture.clear();
        var page = repository.findPage(query);
        assertTrue(page.total() > 0, "total=" + page.total() + ", size=" + page.data().size());
        List<String> captured = sqlCapture.snapshots();
        List<String> headCaptured = headSqlCapture.snapshots();
        SqlClassification once = classify(captured);
        SqlClassification headOnce = classify(headCaptured);
        log.info("PAGE_TOTAL={} PAGE_SIZE={}", page.total(), page.data().size());
        log.info("HEAD_SQL_COUNT={}", headCaptured.size());
        log.info("TAIL_SQL_COUNT={}", captured.size());
        log.info("HEAD_SQL_SAMPLES_BEGIN");
        for (String sql : headCaptured) {
            log.info("{}", sql.replace('\n', ' '));
        }
        log.info("HEAD_SQL_SAMPLES_END");
        assertEquals(1, once.salesPageSelects(),
            "分页数据查询应 1 条 sls_order SELECT, sql=" + captured);
        // 按链头捕获结果统计 COUNT，因为分页拦截器可能在后续改写 SQL 或单独执行查询
        long countSql = Math.max(once.salesPageCounts(), headOnce.salesPageCounts());
        assertTrue(once.salesPageSelects() + countSql >= 1, "至少应有业务表 SQL");
        assertTrue(countSql <= 1, "COUNT 至多 1 条, head=" + headCaptured + ", tail=" + captured);
        assertEquals(0, once.sysMenuSql(), "本 harness 不含 sys_menu SQL");
        assertEquals(0, once.roleMenuSql(), "本 harness 用 mock RuntimeProvider，无 sys_role_menu SQL");
        assertEquals(0, once.orgSubtreeSql(), "本 harness 无真实 sys_org SQL");
        assertEquals(0, once.deptSubtreeSql(), "本 harness 无真实 sys_dept SQL");
        assertEquals(0, once.fieldCatalogSql(), "本 harness 无字段目录 SQL");
        assertEquals(1, expandDeptCalls.get(), "多角色相同 CUSTOM_DEPT 根应只展开一次（P2；非 SQL）");
        assertEquals(1, listAssignmentsCalls.get(), "listAssignments 调用次数（非 SQL；生产通过资源规则缓存读取）");
        assertEquals(1, tableFilterCompileCalls.get(), "TableFilterCompiler.compile 调用次数（非 SQL）");

        Map<String, Long> counts = new LinkedHashMap<>();
        counts.put("sales_page_select_sql", once.salesPageSelects());
        counts.put("sales_page_count_sql", countSql);
        counts.put("sales_page_total_sql", once.salesPageSelects() + countSql);
        counts.put("head_beforeQuery_sql_total", (long) headCaptured.size());
        counts.put("tail_beforeQuery_sql_total", (long) captured.size());
        counts.put("page_total_returned", page.total());
        counts.put("sys_menu_sql", once.sysMenuSql());
        counts.put("sys_role_menu_sql", once.roleMenuSql());
        counts.put("sys_org_subtree_sql", once.orgSubtreeSql());
        counts.put("sys_dept_subtree_sql", once.deptSubtreeSql());
        counts.put("field_catalog_sql", once.fieldCatalogSql());
        counts.put("other_sql", once.otherSql());
        counts.put("listAssignments_calls_not_sql", listAssignmentsCalls.get());
        counts.put("expandDept_calls_not_sql", expandDeptCalls.get());
        counts.put("expandOrg_calls_not_sql", expandOrgCalls.get());
        counts.put("tableFilterCompile_calls_not_sql", tableFilterCompileCalls.get());
        counts.put("nameFill_orgNames_calls_not_in_this_harness", 0L);
        counts.put("nameFill_deptNames_calls_not_in_this_harness", 0L);
        counts.put("orderRowsSeeded", (long) ORDER_COUNT);
        counts.put("orgScaleRecorded", (long) ORG_COUNT);
        counts.put("deptScaleRecorded", (long) DEPT_COUNT);
        counts.put("observation_count_not_seen_in_beforeQuery", countSql == 0 ? 1L : 0L);
        counts.put("roleCount", (long) MULTI_ROLE);

        resetCounters();
        long[] latency = SalesPageBaselineStats.measure(WARMUP, ITERATIONS, () -> repository.findPage(query));
        report.add("sales_order_page_multi_role_CUSTOM_DEPT", latency, counts);

        log.info("SQL_SAMPLES_BEGIN");
        for (String sql : once.samples()) {
            log.info("{}", sql.replace('\n', ' '));
        }
        log.info("SQL_SAMPLES_END");

        // pageSize=5，可见记录数为 10，本 H2 测试仍可能只观察到一次 beforeQuery 调用，详见结果文档
        SalesOrderQueryDTO smallPage = new SalesOrderQueryDTO();
        smallPage.setPageNo(1);
        smallPage.setPageSize(5);
        resetCounters();
        sqlCapture.clear();
        headSqlCapture.clear();
        var pageForcedCount = repository.findPage(smallPage);
        List<String> headForced = headSqlCapture.snapshots();
        List<String> tailForced = sqlCapture.snapshots();
        SqlClassification forced = classify(tailForced);
        SqlClassification forcedHead = classify(headForced);
        long forcedCountSql = Math.max(forced.salesPageCounts(), forcedHead.salesPageCounts());
        log.info("FORCED_COUNT_PAGE_TOTAL={} PAGE_SIZE={} HEAD_SQL={} TAIL_SQL={} CLASSIFIED_COUNT_SQL={}",
            pageForcedCount.total(), pageForcedCount.data().size(), headForced.size(), tailForced.size(),
            forcedCountSql);
        log.info("FORCED_SQL_SAMPLES_BEGIN");
        for (String sql : tailForced) {
            log.info("{}", sql.replace('\n', ' '));
        }
        log.info("FORCED_SQL_SAMPLES_END");
        assertEquals(5, pageForcedCount.data().size());
        assertTrue(pageForcedCount.total() >= pageForcedCount.data().size());
        assertEquals(1, forced.salesPageSelects(), "pageSize=5 select, sql=" + tailForced);

        Map<String, Long> forcedCounts = new LinkedHashMap<>();
        forcedCounts.put("sales_page_select_sql", forced.salesPageSelects());
        forcedCounts.put("sales_page_count_sql", forcedCountSql);
        forcedCounts.put("sales_page_total_sql", forced.salesPageSelects() + forcedCountSql);
        forcedCounts.put("head_beforeQuery_sql_total", (long) headForced.size());
        forcedCounts.put("tail_beforeQuery_sql_total", (long) tailForced.size());
        forcedCounts.put("page_total_returned", pageForcedCount.total());
        forcedCounts.put("listAssignments_calls_not_sql", listAssignmentsCalls.get());
        forcedCounts.put("expandDept_calls_not_sql", expandDeptCalls.get());
        forcedCounts.put("tableFilterCompile_calls_not_sql", tableFilterCompileCalls.get());
        forcedCounts.put("roleCount", (long) MULTI_ROLE);
        forcedCounts.put("observation_count_not_seen_in_beforeQuery", forcedCountSql == 0 ? 1L : 0L);
        resetCounters();
        long[] forcedLatency = SalesPageBaselineStats.measure(WARMUP, ITERATIONS,
            () -> repository.findPage(smallPage));
        report.add("sales_order_page_multi_role_CUSTOM_DEPT_pageSize5", forcedLatency, forcedCounts);

        report.print();
        assertEquals(ITERATIONS, latency.length);
        assertTrue(once.salesPageSelects() >= 1);
        log.info("CAPTURED_SQL_COUNT={}", captured.size());
    }

    private void resetCounters() {
        listAssignmentsCalls.reset();
        expandDeptCalls.reset();
        expandOrgCalls.reset();
        tableFilterCompileCalls.reset();
    }

    private static SqlClassification classify(List<String> statements) {
        long salesSelect = 0;
        long salesCount = 0;
        long sysMenu = 0;
        long roleMenu = 0;
        long orgSql = 0;
        long deptSql = 0;
        long fieldCatalog = 0;
        long other = 0;
        List<String> samples = new ArrayList<>();
        for (String raw : statements) {
            String sql = raw == null ? "" : raw.toLowerCase(Locale.ROOT);
            samples.add(raw);
            if (sql.contains("sys_menu")) {
                sysMenu++;
            } else if (sql.contains("sys_role_menu")) {
                roleMenu++;
            } else if (sql.contains("sys_org")) {
                orgSql++;
            } else if (sql.contains("sys_dept")) {
                deptSql++;
            } else if (sql.contains("table_filter") || sql.contains("field_catalog") || sql.contains("sys_dict")) {
                fieldCatalog++;
            } else if (sql.contains("count(") || sql.contains("count (*)") || sql.contains(" count ")) {
                // 分页 COUNT，部分方言/优化后可能不带原表名片段
                if (sql.contains("sls_order") || salesCount == 0) {
                    salesCount++;
                } else {
                    other++;
                }
            } else if (sql.contains("sls_order")) {
                salesSelect++;
            } else {
                other++;
            }
        }
        return new SqlClassification(salesSelect, salesCount, sysMenu, roleMenu, orgSql, deptSql, fieldCatalog, other,
            samples);
    }

    /**
     * 分页基线执行的 SQL 分类统计
     *
     * @param salesPageSelects 订单分页数据查询次数
     * @param salesPageCounts  订单分页计数查询次数
     * @param sysMenuSql       菜单相关 SQL 次数
     * @param roleMenuSql      角色菜单相关 SQL 次数
     * @param orgSubtreeSql    组织子树查询次数
     * @param deptSubtreeSql   部门子树查询次数
     * @param fieldCatalogSql  字段目录查询次数
     * @param otherSql         未归入上述类别的 SQL 次数
     * @param samples          供人工核对的 SQL 样本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private record SqlClassification(long salesPageSelects, long salesPageCounts, long sysMenuSql, long roleMenuSql,
                                     long orgSubtreeSql, long deptSubtreeSql, long fieldCatalogSql, long otherSql,
                                     List<String> samples) {
    }

    /**
     * 在拦截器链末尾捕获最终 BoundSql，包含租户和数据范围条件
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-06
     */
    private static final class SqlCaptureInner implements InnerInterceptor {

        /**
         * 按执行顺序保存的 SQL 文本
         */
        private final List<String> snapshots = new CopyOnWriteArrayList<>();

        @Override
        @SuppressWarnings({"rawtypes", "RedundantSuppression"})
        public void beforeQuery(Executor executor, MappedStatement ms, Object parameter, RowBounds rowBounds,
                                ResultHandler resultHandler, BoundSql boundSql) {
            snapshots.add(PluginUtils.mpBoundSql(boundSql).sql());
        }

        void clear() {
            snapshots.clear();
        }

        List<String> snapshots() {
            return List.copyOf(snapshots);
        }
    }
}
