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

import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.common.time.TimeZones;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import com.baomidou.mybatisplus.extension.plugins.inner.InnerInterceptor;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.executor.statement.StatementHandler;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.Environment;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.SqlSession;
import org.apache.ibatis.session.SqlSessionFactory;
import org.apache.ibatis.session.SqlSessionFactoryBuilder;
import org.apache.ibatis.transaction.jdbc.JdbcTransactionFactory;
import org.h2.jdbcx.JdbcDataSource;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 通过真实 SqlSession 在 H2 上验证 UPDATE、DELETE 的数据范围改写
 * 结果通过 JDBC 读取，避免查询拦截影响断言
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeInnerInterceptorSqlSessionTest {

    /**
     * 测试业务表的数据权限列定义
     */
    private static final DataResourceMetadata METADATA
        = DataResourceMetadata.builder()
            .code("workspace.biz.sales-order")
            .labelKey("workspace.biz.sales-order")
            .tableName("biz_sales_order")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .build();

    /**
     * 集成测试使用的 H2 数据源
     */
    private JdbcDataSource dataSource;

    /**
     * 装配测试 Mapper 和拦截器链的会话工厂
     */
    private SqlSessionFactory sqlSessionFactory;

    /**
     * 被测数据范围编译器，验证 SQL 条件与参数
     */
    private DataScopeCompiler conditionCompiler;

    /**
     * 测试拦截器，记录实际执行的 SQL 和参数
     */
    private BoundSqlCaptureInner boundSqlCapture;

    private void stubCondition(String qualifier, SqlCondition condition) {
        when(conditionCompiler.compile(any(), any(), eq(qualifier)))
            .thenAnswer(invocation -> net.sf.jsqlparser.parser.CCJSqlParserUtil.parseCondExpression(condition.sql()));
        when(conditionCompiler.drainParameters()).thenReturn(condition.params());
    }

    @BeforeEach
    void setUp() throws Exception {
        // 范围内外各一条订单，用实际写入结果检查权限条件是否生效
        dataSource = new JdbcDataSource();
        dataSource.setURL("jdbc:h2:mem:data_scope_it_" + UuidUtils.compactUuid()
            + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1");
        dataSource.setUser("sa");
        dataSource.setPassword("");
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("""
                CREATE TABLE biz_sales_order (
                    id BIGINT PRIMARY KEY,
                    org_id BIGINT NOT NULL DEFAULT 1,
                    dept_id BIGINT NOT NULL,
                    status VARCHAR(32) NOT NULL DEFAULT 'OPEN',
                    bill_type VARCHAR(32) NOT NULL DEFAULT 'OTHER',
                    remark VARCHAR(64),
                    deleted SMALLINT NOT NULL DEFAULT 0
                )
                """);
            statement.execute("INSERT INTO biz_sales_order (id, dept_id, remark) VALUES (1, 200, 'in')");
            statement.execute("INSERT INTO biz_sales_order (id, dept_id, remark) VALUES (2, 999, 'out')");
        }

        DataResourceRegistry registry = mock(DataResourceRegistry.class);
        when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        when(registry.tableNames()).thenReturn(List.of("biz_sales_order"));
        conditionCompiler = mock(DataScopeCompiler.class);
        DataScopeInnerInterceptor dataScopeInterceptor
            = new DataScopeInnerInterceptor(registry, conditionCompiler);
        boundSqlCapture = new BoundSqlCaptureInner();

        // 先改写再采集，使采集结果对应即将预编译的 SQL
        MybatisPlusInterceptor mybatisPlusInterceptor = new MybatisPlusInterceptor();
        mybatisPlusInterceptor.addInnerInterceptor(dataScopeInterceptor);
        mybatisPlusInterceptor.addInnerInterceptor(boundSqlCapture);

        Configuration configuration = new Configuration();
        configuration.setMapUnderscoreToCamelCase(true);
        configuration.addInterceptor(mybatisPlusInterceptor);
        configuration.addMapper(BizSalesOrderMapper.class);
        configuration.setEnvironment(new Environment("test", new JdbcTransactionFactory(), dataSource));
        sqlSessionFactory = new SqlSessionFactoryBuilder().build(configuration);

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
    void scopedUpdateAffectsOnlyInScopeRowsAndFinalBoundSqlContainsCondition() throws Exception {
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")", List.of(200L)));

        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            BizSalesOrderMapper mapper = session.getMapper(BizSalesOrderMapper.class);
            MappedStatement ms = session.getConfiguration()
                .getMappedStatement(BizSalesOrderMapper.class.getName() + ".updateRemark");
            Map<String, Object> inParams = Map.of("id", 1L, "remark", "ok-in");
            BoundSql unrewritten = ms.getBoundSql(inParams);
            assertFalse(unrewritten.getSql().toLowerCase().contains("dept_id"),
                "MappedStatement#getBoundSql 每次新建，不应已含范围条件");

            boundSqlCapture.clear();
            assertEquals(1, mapper.updateRemark(1L, "ok-in"));
            assertEquals(0, mapper.updateRemark(2L, "ok-out"));
            assertEquals("ok-in", readRemarkByJdbc(1L));
            assertEquals("out", readRemarkByJdbc(2L));

            List<CapturedBoundSql> prepared = boundSqlCapture.captures();
            assertEquals(2, prepared.size());
            assertTrue(prepared.stream().allMatch(capture -> capture.sql().toLowerCase().contains("dept_id")),
                "最终 BoundSql 必须含范围条件: " + prepared);
            assertTrue(prepared.stream().allMatch(CapturedBoundSql::rewrittenFlag));
            assertTrue(prepared.stream().allMatch(capture -> capture.sql().contains("?")));
        }
    }

    @Test
    void scopedDeleteIsRestrictedAndFinalBoundSqlContainsCondition() throws Exception {
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")", List.of(200L)));

        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            BizSalesOrderMapper mapper = session.getMapper(BizSalesOrderMapper.class);
            boundSqlCapture.clear();
            assertEquals(0, mapper.deleteById(2L));
            assertEquals(1, mapper.deleteById(1L));
            assertEquals(0, countByJdbc(1L));
            assertEquals(1, countByJdbc(2L));

            List<CapturedBoundSql> prepared = boundSqlCapture.captures();
            assertEquals(2, prepared.size());
            assertTrue(prepared.getFirst().sql().toUpperCase().contains("DELETE"));
            assertTrue(prepared.stream().allMatch(capture -> capture.sql().toLowerCase().contains("dept_id")));
            assertTrue(prepared.stream().allMatch(CapturedBoundSql::rewrittenFlag));
        }
    }

    @Test
    void scopedExistsUsesReadConditionThroughSqlSession() {
        stubCondition("biz_sales_order", SqlCondition.noRows());
        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            assertFalse(session.getMapper(BizSalesOrderMapper.class).existsAnyOrder());
        }
        org.mockito.Mockito.verify(conditionCompiler).compile(METADATA, DataScopeAction.READ, "biz_sales_order");
    }

    @Test
    void noneScopeCannotModifyAndFinalBoundSqlIsDeny() throws Exception {
        stubCondition("biz_sales_order", SqlCondition.noRows());

        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            BizSalesOrderMapper mapper = session.getMapper(BizSalesOrderMapper.class);
            boundSqlCapture.clear();
            assertEquals(0, mapper.updateRemark(1L, "blocked"));
            assertEquals("in", readRemarkByJdbc(1L));

            List<CapturedBoundSql> prepared = boundSqlCapture.captures();
            assertEquals(1, prepared.size());
            String sql = prepared.getFirst().sql();
            assertTrue(sql.contains("1 = 0") || sql.contains("1=0"), sql);
            assertTrue(prepared.getFirst().rewrittenFlag());
        }
    }

    @Test
    void dynamicSqlUpdateIsScopedAndFinalBoundSqlContainsCondition() throws Exception {
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")", List.of(200L)));

        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            BizSalesOrderMapper mapper = session.getMapper(BizSalesOrderMapper.class);
            MappedStatement ms = session.getConfiguration()
                .getMappedStatement(BizSalesOrderMapper.class.getName() + ".updateRemarkDynamic");
            Map<String, Object> params = Map.of("id", 1L, "remark", "dyn", "touch", true);
            // 直接从映射语句生成的动态 SQL 尚未进入拦截器，用作对照
            BoundSql unrewritten = ms.getBoundSql(params);
            assertFalse(unrewritten.getSql().toLowerCase().contains("dept_id"),
                "动态 SQL 在 MappedStatement#getBoundSql 上也不应已含范围条件");

            // 用 JDBC 核对实际写入结果，避免查询拦截器隐藏范围外的订单
            boundSqlCapture.clear();
            assertEquals(1, mapper.updateRemarkDynamic(1L, "dyn", true));
            assertEquals(0, mapper.updateRemarkDynamic(2L, "dyn-out", true));
            assertEquals("dyn", readRemarkByJdbc(1L));
            assertEquals("out", readRemarkByJdbc(2L));

            // 即将预编译的 BoundSql 应包含权限条件，参数仍通过占位符绑定
            List<CapturedBoundSql> prepared = boundSqlCapture.captures();
            assertEquals(2, prepared.size(), "动态 SQL 两次 UPDATE 各应捕获一次最终 BoundSql");
            for (CapturedBoundSql capture : prepared) {
                assertTrue(capture.sql().toUpperCase().contains("UPDATE"), capture.sql());
                assertTrue(capture.sql().toLowerCase().contains("dept_id"),
                    "真正执行前的最终 BoundSql 必须含数据范围条件: " + capture.sql());
                assertTrue(capture.rewrittenFlag());
                assertFalse(capture.sql().contains(SqlParameterMarker.PREFIX), capture.sql());
                assertTrue(capture.sql().contains("?"), capture.sql());
            }
        }
    }

    @Test
    void updateWithOrWhereAndOrScopeOnlyAffectsIntersectionRowsAndKeepsParamOrder() throws Exception {
        seedOrScenarioRows();
        stubOrScopeCondition();

        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            BizSalesOrderMapper mapper = session.getMapper(BizSalesOrderMapper.class);
            boundSqlCapture.clear();
            assertEquals(2, mapper.updateByStatusOrBillType("touched", "OPEN", "SAMPLE"));

            assertEquals("touched", readRemarkByJdbc(10L));
            assertEquals("leak-candidate", readRemarkByJdbc(11L));
            assertEquals("touched", readRemarkByJdbc(12L));
            assertEquals("no-where", readRemarkByJdbc(13L));

            CapturedBoundSql capture = boundSqlCapture.captures().getFirst();
            assertTrue(capture.sql().toUpperCase().contains("UPDATE"), capture.sql());
            assertTrue(capture.sql().contains(" AND "), capture.sql());
            assertParameterOrder(capture, List.of("remark", "status", "billType"), List.of(200L, 100L));
        }
    }

    @Test
    void deleteWithOrWhereAndOrScopeOnlyAffectsIntersectionRowsAndKeepsParamOrder() throws Exception {
        seedOrScenarioRows();
        stubOrScopeCondition();

        try (SqlSession session = sqlSessionFactory.openSession(true)) {
            BizSalesOrderMapper mapper = session.getMapper(BizSalesOrderMapper.class);
            boundSqlCapture.clear();
            assertEquals(2, mapper.deleteByStatusOrBillType("OPEN", "SAMPLE"));

            assertEquals(0, countByJdbc(10L));
            assertEquals(1, countByJdbc(11L));
            assertEquals(0, countByJdbc(12L));
            assertEquals(1, countByJdbc(13L));

            CapturedBoundSql capture = boundSqlCapture.captures().getFirst();
            assertTrue(capture.sql().toUpperCase().contains("DELETE"), capture.sql());
            assertTrue(capture.sql().contains(" AND "), capture.sql());
            assertParameterOrder(capture, List.of("status", "billType"), List.of(200L, 100L));
        }
    }

    private void stubOrScopeCondition() {
        stubCondition("biz_sales_order", new SqlCondition(
                "(biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0)
                    + ")) OR (biz_sales_order.org_id IN (" + SqlParameterMarker.at(1) + "))",
                List.of(200L, 100L)));
    }

    private void seedOrScenarioRows() throws SQLException {
        try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
            statement.execute("DELETE FROM biz_sales_order");
            // 订单 10 和 12 同时满足原 WHERE 条件与数据范围，11 和 13 各只满足其中一项
            statement.execute("""
                INSERT INTO biz_sales_order (id, org_id, dept_id, status, bill_type, remark) VALUES
                (10, 1, 200, 'OPEN', 'OTHER', 'in-dept'),
                (11, 999, 999, 'OPEN', 'OTHER', 'leak-candidate'),
                (12, 100, 999, 'CLOSED', 'SAMPLE', 'in-org'),
                (13, 1, 200, 'CLOSED', 'OTHER', 'no-where')
                """);
        }
    }

    private static void assertParameterOrder(CapturedBoundSql capture, List<String> originalProperties,
                                             List<Object> scopeValues) {
        List<String> properties = capture.parameterProperties();
        assertEquals(originalProperties.size() + scopeValues.size(), properties.size(), properties.toString());
        for (int index = 0; index < originalProperties.size(); index++) {
            assertEquals(originalProperties.get(index), properties.get(index));
        }
        List<Object> actualScopeValues = new ArrayList<>();
        for (int index = originalProperties.size(); index < properties.size(); index++) {
            String property = properties.get(index);
            assertTrue(property.startsWith("__dataScope_"), property);
            assertTrue(capture.additionalParameters().containsKey(property), property);
            actualScopeValues.add(capture.additionalParameters().get(property));
        }
        assertEquals(scopeValues, actualScopeValues);
    }

    /**
     * 通过 JDBC 读取数据库中的备注，核对写入结果时不受 SELECT 的数据范围过滤
     *
     * @param id 待读取订单主键
     * @return {@link String} 数据库中实际保存的备注
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private String readRemarkByJdbc(long id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                 "SELECT remark FROM biz_sales_order WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next(), "缺少 id=" + id + " 的行");
                return resultSet.getString(1);
            }
        }
    }

    private int countByJdbc(long id) throws SQLException {
        try (Connection connection = dataSource.getConnection();
             PreparedStatement statement = connection.prepareStatement(
                 "SELECT COUNT(1) FROM biz_sales_order WHERE id = ?")) {
            statement.setLong(1, id);
            try (ResultSet resultSet = statement.executeQuery()) {
                assertTrue(resultSet.next());
                return resultSet.getInt(1);
            }
        }
    }

    /**
     * 在数据范围改写后捕获 UPDATE、DELETE 的最终 BoundSql
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static final class BoundSqlCaptureInner implements InnerInterceptor {

        /**
         * 按执行顺序保存的 SQL 改写结果
         */
        private final List<CapturedBoundSql> captures = new CopyOnWriteArrayList<>();

        @Override
        public void beforePrepare(StatementHandler sh, Connection connection, Integer transactionTimeout) {
            PluginUtils.MPStatementHandler handler = PluginUtils.mpStatementHandler(sh);
            MappedStatement mappedStatement = handler.mappedStatement();
            SqlCommandType type = mappedStatement.getSqlCommandType();
            if (type != SqlCommandType.UPDATE && type != SqlCommandType.DELETE) {
                return;
            }
            BoundSql boundSql = handler.boundSql();
            List<String> properties = boundSql.getParameterMappings().stream()
                .map(ParameterMapping::getProperty)
                .toList();
            Map<String, Object> additional = new LinkedHashMap<>();
            for (String property : properties) {
                if (property.startsWith("__dataScope_") && boundSql.hasAdditionalParameter(property)) {
                    additional.put(property, boundSql.getAdditionalParameter(property));
                }
            }
            captures.add(new CapturedBoundSql(
                boundSql.getSql(),
                boundSql.hasAdditionalParameter(DataScopeInnerInterceptor.REWRITTEN_FLAG),
                properties,
                Map.copyOf(additional)));
        }

        private void clear() {
            captures.clear();
        }

        private List<CapturedBoundSql> captures() {
            return List.copyOf(captures);
        }
    }

    /**
     * 拦截器处理后的 SQL 与参数绑定记录
     *
     * @param sql                  最终交给语句处理器的 SQL
     * @param rewrittenFlag        是否已标记为完成数据范围改写
     * @param parameterProperties  按绑定顺序排列的参数属性名
     * @param additionalParameters 数据范围改写追加的参数值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private record CapturedBoundSql(String sql, boolean rewrittenFlag, List<String> parameterProperties,
                                   Map<String, Object> additionalParameters) {
    }

    /**
     * 仅写路径 Mapper；读回校验不用 Mapper SELECT，以免被数据范围拦截
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    interface BizSalesOrderMapper {

        boolean existsAnyOrder();

        int updateRemark(@Param("id") Long id, @Param("remark") String remark);

        int updateRemarkDynamic(@Param("id") Long id, @Param("remark") String remark, @Param("touch") boolean touch);

        int updateByStatusOrBillType(@Param("remark") String remark, @Param("status") String status,
                                     @Param("billType") String billType);

        int deleteByStatusOrBillType(@Param("status") String status, @Param("billType") String billType);

        int deleteById(@Param("id") Long id);
    }
}
