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

import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTableRegistry;
import org.mockito.Spy;
import static org.mockito.Mockito.verify;
import java.sql.SQLException;
import cn.zclabs.panova.common.time.TimeZones;
import com.baomidou.mybatisplus.core.toolkit.PluginUtils;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlTextScanner;
import org.apache.ibatis.mapping.BoundSql;
import org.apache.ibatis.mapping.MappedStatement;
import org.apache.ibatis.mapping.ParameterMapping;
import org.apache.ibatis.mapping.SqlCommandType;
import org.apache.ibatis.session.Configuration;
import org.apache.ibatis.session.ResultHandler;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.when;

/**
 * 数据范围拦截器测试，缺少权限上下文时拒绝访问受控表，未登记的表不追加范围条件，新增占位符保持原参数顺序
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class DataScopeInnerInterceptorTest {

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

    @Spy
    private DataResourceRegistry registry = new DataResourceRegistry(new TenantIgnoreTableRegistry(List.of()));

    @Mock
    private DataScopeCompiler conditionCompiler;

    @Mock
    private MappedStatement mappedStatement;

    /**
     * 被测数据范围拦截器，验证查询与写入 SQL 改写
     */
    private DataScopeInnerInterceptor interceptor;

    /**
     * 测试使用的 MyBatis 配置及语句登记
     */
    private Configuration configuration;

    private void stubCondition(String qualifier, SqlCondition condition) {
        when(conditionCompiler.compile(any(), any(), eq(qualifier)))
            .thenAnswer(invocation -> net.sf.jsqlparser.parser.CCJSqlParserUtil.parseCondExpression(condition.sql()));
        when(conditionCompiler.drainParameters()).thenReturn(condition.params());
    }

    @BeforeEach
    void setUp() {
        org.springframework.test.util.ReflectionTestUtils.setField(registry, "byTableName", Map.of("biz_sales_order", METADATA));
        interceptor = new DataScopeInnerInterceptor(registry, conditionCompiler);
        lenient().when(registry.tableNames()).thenReturn(List.of("biz_sales_order", "biz_customer"));
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        lenient().when(conditionCompiler.compile(any(), any(), anyString()))
            .thenAnswer(invocation -> net.sf.jsqlparser.parser.CCJSqlParserUtil.parseCondExpression(
                invocation.<String>getArgument(2) + ".created_by = 7"));
        configuration = new Configuration();
        lenient().when(mappedStatement.getId()).thenReturn("demo.list");
        lenient().when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.SELECT);
        lenient().when(mappedStatement.getConfiguration()).thenReturn(configuration);
        UserContextHolder.set(new UserContext(7L, "acct", "name", "nick", null,
            List.of(10L), List.of("R"), List.of(100L), 100L, "org",
            List.of(200L), 200L, "deptA", List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void missingHolderOnRegisteredTableIsDenied() throws SQLException {
        DataScopeContextHolder.clear();
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        BoundSql boundSql = boundSql("SELECT id FROM biz_sales_order WHERE status = ?", List.of("p1"));
        assertThrows(BizException.class, () -> interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
    }

    @Test
    void missingHolderOnUnionMentioningRegisteredTableIsDenied() throws SQLException {
        DataScopeContextHolder.clear();
        when(registry.tableNames()).thenReturn(List.of("biz_sales_order"));
        BoundSql boundSql = boundSql(
            "SELECT id FROM other_table UNION SELECT id FROM biz_sales_order WHERE status = ?",
            List.of("p1"));
        assertThrows(BizException.class, () -> interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
    }

    @Test
    void missingHolderOnUnknownTableIsSkipped() throws SQLException {
        DataScopeContextHolder.clear();
        lenient().when(registry.findByTableName("sys_dict")).thenReturn(Optional.empty());
        BoundSql boundSql = boundSql("SELECT id FROM sys_dict WHERE code = ?", List.of("p1"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals("SELECT id FROM sys_dict WHERE code = ?", boundSql.getSql());
    }

    @Test
    void missingHolderOnExistsQueryIsSkipped() throws SQLException {
        DataScopeContextHolder.clear();
        BoundSql boundSql = boundSql("SELECT EXISTS (SELECT 1 FROM sys_user_role ur WHERE ur.user_id = ?)",
            List.of("userId"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals("SELECT EXISTS (SELECT 1 FROM sys_user_role ur WHERE ur.user_id = ?)", boundSql.getSql());
    }

    @Test
    void missingHolderOnExistsAgainstRegisteredTableIsDenied() throws SQLException {
        DataScopeContextHolder.clear();
        when(registry.tableNames()).thenReturn(List.of("biz_sales_order"));
        BoundSql boundSql = boundSql("SELECT EXISTS (SELECT 1 FROM biz_sales_order)", List.of());
        assertThrows(BizException.class, () -> interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
    }

    @Test
    void scopedExistsAgainstExpectedTableIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("SELECT EXISTS (SELECT 1 FROM biz_sales_order)", List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("biz_sales_order.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("biz_sales_order"));
    }

    @Test
    void scopedCteReferencingExpectedTableIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("""
            WITH x AS (
                SELECT * FROM biz_sales_order
            )
            SELECT * FROM x
            """, List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("biz_sales_order.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("biz_sales_order"));
    }

    @Test
    void scopedJoinOfExpectedTableIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("""
            SELECT u.id
            FROM sys_user u
            JOIN biz_sales_order so ON so.created_by = u.id
            """, List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("so.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("so"));
    }

    @Test
    void scopedNestedExistsAgainstExpectedTableIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("""
            SELECT id
            FROM sys_dict
            WHERE EXISTS (
                SELECT 1 FROM biz_sales_order so WHERE so.bill_no = ?
            )
            """, List.of("billNo"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("so.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("so"));
    }

    @Test
    void scopedDirectReadOfAnotherRegisteredTableIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        DataResourceMetadata customer = DataResourceMetadata.builder()
            .code("workspace.biz.customer")
            .labelKey("workspace.biz.customer")
            .tableName("biz_customer")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .build();
        lenient().when(registry.findByTableName("biz_customer")).thenReturn(Optional.of(customer));
        BoundSql boundSql = boundSql("SELECT id FROM biz_customer", List.of());

        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("biz_customer.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("biz_customer"));
    }

    @Test
    void malformedSqlMentioningResourceIsDenied() {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("SELECT id FROM biz_sales_order WHERE (", List.of());
        assertThrows(BizException.class, () -> interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
    }

    @Test
    void scopedUnionWithoutResourceTablesIsSkipped() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("SELECT id FROM sys_dict UNION SELECT id FROM sys_user", List.of());

        String original = boundSql.getSql();
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals(original, boundSql.getSql());
    }

    @Test
    void scopedOuterTableWithSelfJoinIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        BoundSql boundSql = boundSql("""
            SELECT so.id
            FROM biz_sales_order so
            JOIN biz_sales_order other ON other.id = so.id
            """, List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("so.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("so"));
        assertTrue(boundSql.getSql().contains("other.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("other"));
    }

    @Test
    void scopedOuterTableWithNestedRegisteredReadIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        BoundSql boundSql = boundSql("""
            SELECT so.id
            FROM biz_sales_order so
            WHERE EXISTS (SELECT 1 FROM biz_sales_order nested WHERE nested.id = so.id)
            """, List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("so.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("so"));
        assertTrue(boundSql.getSql().contains("nested.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("nested"));
    }

    @Test
    void scopedOuterTableWithAnotherRegisteredJoinIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        DataResourceMetadata customer = DataResourceMetadata.builder()
            .code("workspace.biz.customer")
            .labelKey("workspace.biz.customer")
            .tableName("biz_customer")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .orgColumn("org_id")
            .deptColumn("dept_id")
            .filterFields(List.of("billType"))
            .build();
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        lenient().when(registry.findByTableName("biz_customer")).thenReturn(Optional.of(customer));
        BoundSql boundSql = boundSql("""
            SELECT so.id
            FROM biz_sales_order so
            JOIN biz_customer customer ON customer.id = so.customer_id
            """, List.of());

        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);

        assertTrue(boundSql.getSql().contains("so.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("so"));
        assertTrue(boundSql.getSql().contains("customer.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("customer"));
    }

    @Test
    void scopedOuterTableWithUnregisteredJoinIsRewritten() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        lenient().when(registry.findByTableName("sys_org")).thenReturn(Optional.empty());
        stubCondition("so", SqlCondition.noRows());
        BoundSql boundSql = boundSql("""
            SELECT so.id
            FROM biz_sales_order so
            JOIN sys_org org ON org.id = so.org_id
            """, List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.hasAdditionalParameter(DataScopeInnerInterceptor.REWRITTEN_FLAG));
    }

    @Test
    void scopedUnionMentioningExpectedTableIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql(
            "SELECT id FROM sys_dict UNION SELECT id FROM biz_sales_order", List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("biz_sales_order.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("biz_sales_order"));
    }

    @Test
    void scopedSchemaQualifiedExpectedTableInSubqueryIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql(
            "SELECT EXISTS (SELECT 1 FROM public.biz_sales_order)", List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("biz_sales_order.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("biz_sales_order"));
    }

    @Test
    void scopedQuotedExpectedTableInSubqueryIsFiltered() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql(
            "SELECT EXISTS (SELECT 1 FROM \"biz_sales_order\" so)", List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertTrue(boundSql.getSql().contains("so.created_by = 7"), boundSql.getSql());
        verify(conditionCompiler).compile(any(), eq(DataScopeAction.READ), eq("so"));
    }

    @Test
    void scopedTableNameInIgnoredTextIsSkipped() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("""
            SELECT id FROM sys_dict
            WHERE remark = 'biz_sales_order'
            -- biz_sales_order
            /* nested /* biz_sales_order */ still */
            AND body = $tag$ biz_sales_order $tag$
            """, List.of());
        String original = boundSql.getSql();
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals(original, boundSql.getSql());
    }

    @Test
    void unscopedSkipsExistsAgainstExpectedTable() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        BoundSql boundSql = boundSql("SELECT EXISTS (SELECT 1 FROM biz_sales_order)", List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals("SELECT EXISTS (SELECT 1 FROM biz_sales_order)", boundSql.getSql());
    }

    @Test
    void otherTableIsNotRewritten() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("SELECT id FROM sys_org WHERE parent_id = ?", List.of("p1"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals("SELECT id FROM sys_org WHERE parent_id = ?", boundSql.getSql());
    }

    @Test
    void unscopedContextSkipsEvenRegisteredTable() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        BoundSql boundSql = boundSql("SELECT id FROM biz_sales_order", List.of());
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals("SELECT id FROM biz_sales_order", boundSql.getSql());
    }

    @Test
    void placeholdersKeepOriginalOrder() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("so", new SqlCondition(
                "so.dept_id IN (" + SqlParameterMarker.at(0) + ")", List.of(300L)));
        BoundSql boundSql = boundSql("SELECT id FROM biz_sales_order so WHERE so.status = ? AND so.id = ?",
            List.of("status", "id"));

        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);

        String sql = PluginUtils.mpBoundSql(boundSql).sql();
        assertTrue(sql.contains("?"));
        assertFalse(sql.toLowerCase().contains("tenant_id"));
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals(3, mappings.size());
        assertEquals("status", mappings.get(0).getProperty());
        assertEquals("id", mappings.get(1).getProperty());
        assertTrue(mappings.get(2).getProperty().startsWith("__dataScope_"));
        verify(conditionCompiler).compile(METADATA, DataScopeAction.READ, "so");
    }

    @Test
    void keepsEscapedKeywordBindingsWhenScopingNestedFileSearch() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        when(registry.tableNames()).thenReturn(List.of("sys_file"));
        when(registry.findByTableName("sys_file")).thenReturn(Optional.of(METADATA));
        stubCondition("f", new SqlCondition("f.created_by = " + SqlParameterMarker.at(0), List.of(7L)));
        BoundSql boundSql = boundSql("""
            SELECT * FROM sys_task WHERE deleted = 0 AND created_by = ? AND tenant_id IS NULL
              AND (business_no ILIKE ? ESCAPE '\\'
                OR CAST(payload AS TEXT) ILIKE ? ESCAPE '\\'
                OR CAST(result AS TEXT) ILIKE ? ESCAPE '\\'
                OR EXISTS (SELECT 1 FROM sys_file f WHERE f.deleted = 0
                    AND f.tenant_id IS NOT DISTINCT FROM sys_task.tenant_id AND f.business_id = sys_task.id
                    AND f.original_name ILIKE ? ESCAPE '\\'))
            """, List.of("owner", "number", "payload", "result", "filename"));

        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);

        assertTrue(boundSql.getSql().contains("f.created_by = ?"), boundSql.getSql());
        assertEquals(List.of("owner", "number", "payload", "result", "filename", "__dataScope_0"),
            boundSql.getParameterMappings().stream().map(ParameterMapping::getProperty).toList());
        assertEquals(7L, boundSql.getAdditionalParameter("__dataScope_0"));
    }

    @Test
    void largeScopeListKeepsOriginalAndScopeParameterOrder() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        int size = 3000;
        List<Object> deptIds = new ArrayList<>();
        StringBuilder markers = new StringBuilder();
        for (int index = 0; index < size; index++) {
            deptIds.add(1000L + index);
            markers.append(index == 0 ? "" : ", ").append(SqlParameterMarker.at(index));
        }
        deptIds.add(7L);
        stubCondition("so", new SqlCondition("(so.dept_id IN (" + markers + ")) OR (so.created_by IN ("
            + SqlParameterMarker.at(size) + "))", deptIds));
        BoundSql boundSql = boundSql("SELECT id FROM biz_sales_order so WHERE so.status = ? ORDER BY so.id LIMIT ?",
            List.of("status", "limit"));

        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);

        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals(size + 3, mappings.size());
        assertEquals("status", mappings.get(0).getProperty());
        assertEquals("limit", mappings.get(mappings.size() - 1).getProperty());
        for (int index = 0; index <= size; index++) {
            String name = mappings.get(index + 1).getProperty();
            assertEquals(deptIds.get(index), boundSql.getAdditionalParameter(name));
        }
        assertEquals(mappings.size(), SqlTextScanner.countJdbcPlaceholders(boundSql.getSql()));
    }

    @Test
    void scopeMarkerInsideStringLiteralIsDenied() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        stubCondition("so", new SqlCondition("so.remark = '" + SqlParameterMarker.at(0) + "'", List.of(1L)));
        BoundSql boundSql = boundSql("SELECT id FROM biz_sales_order so", List.of());

        assertThrows(BizException.class,
            () -> interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql));
    }

    @Test
    void updatePrepareGetsSameCondition() throws SQLException {
        // 直接校验 beforePrepare；完整执行链由 SqlSession 集成测试覆盖
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.UPDATE);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", SqlCondition.noRows());
        BoundSql boundSql = boundSql("UPDATE biz_sales_order SET remark = ? WHERE id = ?", List.of("remark", "id"));
        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);
        String sql = PluginUtils.mpBoundSql(boundSql).sql();
        assertTrue(sql.contains("1 = 0"));
        assertTrue(boundSql.hasAdditionalParameter(DataScopeInnerInterceptor.REWRITTEN_FLAG));
        verify(conditionCompiler).compile(METADATA, DataScopeAction.WRITE, "biz_sales_order");
    }

    @Test
    void deletePrepareGetsSameCondition() throws SQLException {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.DELETE);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", SqlCondition.noRows());
        BoundSql boundSql = boundSql("DELETE FROM biz_sales_order WHERE id = ?", List.of("id"));
        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);
        String sql = PluginUtils.mpBoundSql(boundSql).sql();
        assertTrue(sql.contains("1 = 0"));
        verify(conditionCompiler).compile(METADATA, DataScopeAction.WRITE, "biz_sales_order");
    }

    @Test
    void orWhereAndOrScopeStayGrouped() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("so", new SqlCondition(
                "(so.dept_id IN (" + SqlParameterMarker.at(0) + ")) OR (so.org_id IN ("
                    + SqlParameterMarker.at(1) + "))",
                List.of(200L, 100L)));
        BoundSql boundSql = boundSql(
            "SELECT id FROM biz_sales_order so WHERE so.status = ? OR so.bill_type = ?",
            List.of("status", "billType"));

        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);

        String sql = PluginUtils.mpBoundSql(boundSql).sql();
        assertTrue(sql.contains("(so.status = ? OR so.bill_type = ?)"));
        assertTrue(sql.toLowerCase().contains(" and "));
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals(4, mappings.size());
        assertEquals("status", mappings.get(0).getProperty());
        assertEquals("billType", mappings.get(1).getProperty());
        assertTrue(mappings.get(2).getProperty().startsWith("__dataScope_"));
        assertTrue(mappings.get(3).getProperty().startsWith("__dataScope_"));
        assertEquals(200L, boundSql.getAdditionalParameter(mappings.get(2).getProperty()));
        assertEquals(100L, boundSql.getAdditionalParameter(mappings.get(3).getProperty()));
    }

    @Test
    void updateOrWhereAndOrScopeKeepsParameterMappingOrder() throws SQLException {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.UPDATE);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "(biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0)
                    + ")) OR (biz_sales_order.org_id IN (" + SqlParameterMarker.at(1) + "))",
                List.of(200L, 100L)));
        BoundSql boundSql = boundSql(
            "UPDATE biz_sales_order SET remark = ? WHERE status = ? OR bill_type = ?",
            List.of("remark", "status", "billType"));

        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);

        String sql = PluginUtils.mpBoundSql(boundSql).sql();
        assertTrue(sql.contains(" AND "), sql);
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals(5, mappings.size());
        assertEquals("remark", mappings.get(0).getProperty());
        assertEquals("status", mappings.get(1).getProperty());
        assertEquals("billType", mappings.get(2).getProperty());
        assertTrue(mappings.get(3).getProperty().startsWith("__dataScope_"));
        assertTrue(mappings.get(4).getProperty().startsWith("__dataScope_"));
        assertEquals(200L, boundSql.getAdditionalParameter(mappings.get(3).getProperty()));
        assertEquals(100L, boundSql.getAdditionalParameter(mappings.get(4).getProperty()));
    }

    @Test
    void updateAssignmentSubqueriesUseReadBeforeTargetWrite() {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.UPDATE);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("""
            UPDATE biz_sales_order target
            SET (status, remark) = (
                ?,
                (SELECT source_remark.remark FROM biz_sales_order source_remark WHERE source_remark.id = ?)
            ), bill_type = (
                SELECT source_type.bill_type FROM biz_sales_order source_type WHERE source_type.id = ?
            )
            WHERE target.id = ?
            """, List.of("status", "remarkSourceId", "typeSourceId", "id"));

        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);

        String sql = boundSql.getSql();
        assertTrue(sql.contains("source_remark.created_by = 7"), sql);
        assertTrue(sql.contains("source_type.created_by = 7"), sql);
        assertTrue(sql.contains("target.created_by = 7"), sql);
        assertEquals(List.of("status", "remarkSourceId", "typeSourceId", "id"),
            boundSql.getParameterMappings().stream().map(ParameterMapping::getProperty).toList());
        var order = org.mockito.Mockito.inOrder(conditionCompiler);
        order.verify(conditionCompiler).compile(METADATA, DataScopeAction.READ, "source_remark");
        order.verify(conditionCompiler).compile(METADATA, DataScopeAction.READ, "source_type");
        order.verify(conditionCompiler).compile(METADATA, DataScopeAction.WRITE, "target");
    }

    @Test
    void deleteOrWhereAndOrScopeKeepsParameterMappingOrder() throws SQLException {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.DELETE);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "(biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0)
                    + ")) OR (biz_sales_order.org_id IN (" + SqlParameterMarker.at(1) + "))",
                List.of(200L, 100L)));
        BoundSql boundSql = boundSql(
            "DELETE FROM biz_sales_order WHERE status = ? OR bill_type = ?",
            List.of("status", "billType"));

        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);

        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals(4, mappings.size());
        assertEquals("status", mappings.get(0).getProperty());
        assertEquals("billType", mappings.get(1).getProperty());
        assertEquals(200L, boundSql.getAdditionalParameter(mappings.get(2).getProperty()));
        assertEquals(100L, boundSql.getAdditionalParameter(mappings.get(3).getProperty()));
    }

    @Test
    void prepareSkipsInsert() throws SQLException {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.INSERT);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        BoundSql boundSql = boundSql("INSERT INTO biz_sales_order (id) VALUES (?)", List.of("id"));
        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);
        assertEquals("INSERT INTO biz_sales_order (id) VALUES (?)", boundSql.getSql());
        org.mockito.Mockito.verify(conditionCompiler, org.mockito.Mockito.never()).compile(any(), any(), any());
    }

    @Test
    void insertSelectReadingRegisteredTableIsFiltered() throws SQLException {
        when(mappedStatement.getSqlCommandType()).thenReturn(SqlCommandType.INSERT);
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        BoundSql boundSql = boundSql(
            "INSERT INTO biz_sales_order_archive (id) SELECT id FROM biz_sales_order", List.of());
        interceptor.beforePrepare(new TestStatementHandler(mappedStatement, boundSql), null, null);
        assertTrue(boundSql.getSql().contains("biz_sales_order.created_by = 7"));
        verify(conditionCompiler).compile(METADATA, DataScopeAction.READ, "biz_sales_order");
    }

    @Test
    void existingDataScopeParameterNameIsSkipped() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")",
                List.of(200L)));
        BoundSql boundSql = boundSql("SELECT * FROM biz_sales_order WHERE status = ? AND legacy = ?",
            List.of("status", "__dataScope_0"));
        boundSql.setAdditionalParameter("__dataScope_0", "mapper-owned");
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals("__dataScope_1", mappings.get(2).getProperty());
        assertEquals(200L, boundSql.getAdditionalParameter("__dataScope_1"));
        assertEquals("mapper-owned", boundSql.getAdditionalParameter("__dataScope_0"));
        assertSame(DataScopeInnerInterceptor.REWRITTEN_MARKER,
            boundSql.getAdditionalParameter(DataScopeInnerInterceptor.REWRITTEN_FLAG));
    }

    @Test
    void nestedParameterMappingRootNameIsReserved() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")",
                List.of(200L)));
        BoundSql boundSql = boundSql("SELECT * FROM biz_sales_order WHERE status = ? AND nested = ?",
            List.of("status", "__dataScope_0.child"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals("__dataScope_0.child", mappings.get(1).getProperty());
        assertEquals("__dataScope_1", mappings.get(2).getProperty());
        assertEquals(200L, boundSql.getAdditionalParameter("__dataScope_1"));
    }

    @Test
    void indexedParameterMappingRootNameIsReserved() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")",
                List.of(200L)));
        BoundSql boundSql = boundSql("SELECT * FROM biz_sales_order WHERE status = ? AND indexed = ?",
            List.of("status", "__dataScope_0[0]"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals("__dataScope_0[0]", mappings.get(1).getProperty());
        assertEquals("__dataScope_1", mappings.get(2).getProperty());
        assertEquals(200L, boundSql.getAdditionalParameter("__dataScope_1"));
    }

    @Test
    void mapperOwnedRewrittenFlagValueDoesNotSkipRewrite() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")",
                List.of(200L)));
        BoundSql boundSql = boundSql("SELECT * FROM biz_sales_order WHERE status = ?", List.of("status"));
        boundSql.setAdditionalParameter(DataScopeInnerInterceptor.REWRITTEN_FLAG, Boolean.TRUE);
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        String sql = PluginUtils.mpBoundSql(boundSql).sql();
        assertTrue(sql.contains("dept_id"), sql);
        assertEquals(200L, boundSql.getAdditionalParameter("__dataScope_0"));
        assertSame(DataScopeInnerInterceptor.REWRITTEN_MARKER,
            boundSql.getAdditionalParameter(DataScopeInnerInterceptor.REWRITTEN_FLAG));
        String afterFirst = sql;
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        assertEquals(afterFirst, PluginUtils.mpBoundSql(boundSql).sql());
    }

    @Test
    void sameBoundSqlMultipleParamsUseDistinctLocalNames() throws SQLException {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        stubCondition("biz_sales_order", new SqlCondition(
                "(biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0)
                    + ")) OR (biz_sales_order.org_id IN (" + SqlParameterMarker.at(1) + "))",
                List.of(200L, 100L)));
        BoundSql boundSql = boundSql("SELECT * FROM biz_sales_order WHERE status = ?", List.of("status"));
        interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
        List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
        assertEquals("__dataScope_0", mappings.get(1).getProperty());
        assertEquals("__dataScope_1", mappings.get(2).getProperty());
        assertEquals(200L, boundSql.getAdditionalParameter("__dataScope_0"));
        assertEquals(100L, boundSql.getAdditionalParameter("__dataScope_1"));
    }

    @Test
    void concurrentBoundSqlMayReuseLocalParameterNamesWithoutCrossTalk() throws Exception {
        // 相同参数索引生成同名参数，用线程 ID 作为值以检查各线程的绑定是否独立
        lenient().when(registry.findByTableName("biz_sales_order")).thenReturn(Optional.of(METADATA));
        when(conditionCompiler.compile(any(), any(), eq("biz_sales_order")))
            .thenAnswer(invocation -> net.sf.jsqlparser.parser.CCJSqlParserUtil.parseCondExpression(
                "biz_sales_order.dept_id IN (" + SqlParameterMarker.at(0) + ")"));
        when(conditionCompiler.drainParameters()).thenAnswer(invocation -> List.of(Thread.currentThread().threadId()));

        UserContext user = UserContextHolder.require();
        int tasks = 100;
        java.util.concurrent.ExecutorService pool = java.util.concurrent.Executors.newFixedThreadPool(16);
        java.util.concurrent.CountDownLatch start = new java.util.concurrent.CountDownLatch(1);
        java.util.List<java.util.concurrent.Future<Long>> futures = new java.util.ArrayList<>();
        for (int index = 0; index < tasks; index++) {
            futures.add(pool.submit(() -> {
                start.await(30, java.util.concurrent.TimeUnit.SECONDS);
                UserContextHolder.set(user);
                DataScopeContextHolder.set(DataScopeContext.scoped());
                try {
                    BoundSql boundSql = boundSql("SELECT * FROM biz_sales_order WHERE status = ?",
                        List.of("status"));
                    interceptor.beforeQuery(null, mappedStatement, null, null, null, boundSql);
                    List<ParameterMapping> mappings = PluginUtils.mpBoundSql(boundSql).parameterMappings();
                    assertEquals("__dataScope_0", mappings.get(1).getProperty());
                    Object value = boundSql.getAdditionalParameter("__dataScope_0");
                    assertEquals(Thread.currentThread().threadId(), value);
                    return (Long) value;
                } finally {
                    DataScopeContextHolder.clear();
                    UserContextHolder.clear();
                }
            }));
        }

        start.countDown();
        for (java.util.concurrent.Future<Long> future : futures) {
            assertNotNull(future.get(60, java.util.concurrent.TimeUnit.SECONDS));
        }
        pool.shutdown();
        assertTrue(pool.awaitTermination(10, java.util.concurrent.TimeUnit.SECONDS));
    }

    /**
     * 模拟 RoutingStatementHandler：PluginUtils.mpStatementHandler 固定读 delegate 上的字段
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    @SuppressWarnings({"unused", "rawtypes"})
    private static final class TestStatementHandler implements org.apache.ibatis.executor.statement.StatementHandler {

        /**
         * 用于模拟 MyBatis 语句处理器内部结构的测试对象
         */
        private final Delegate delegate;

        private TestStatementHandler(MappedStatement mappedStatement, BoundSql boundSql) {
            this.delegate = new Delegate(mappedStatement, boundSql);
        }

        @Override
        public java.sql.Statement prepare(java.sql.Connection connection, Integer transactionTimeout) {
            return null;
        }

        @Override
        public void parameterize(java.sql.Statement statement) {
        }

        @Override
        public void batch(java.sql.Statement statement) {
        }

        @Override
        public int update(java.sql.Statement statement) {
            return 0;
        }

        @Override
        public <E> List<E> query(java.sql.Statement statement, ResultHandler resultHandler) {
            return List.of();
        }

        @Override
        public <E> org.apache.ibatis.cursor.Cursor<E> queryCursor(java.sql.Statement statement) {
            return null;
        }

        @Override
        public BoundSql getBoundSql() {
            return delegate.boundSql;
        }

        @Override
        public org.apache.ibatis.executor.parameter.ParameterHandler getParameterHandler() {
            return null;
        }

        private static final class Delegate {
            /**
             * 被测查询的 MyBatis 语句定义
             */
            private final MappedStatement mappedStatement;
            /**
             * 交给拦截器处理的 SQL 与参数绑定
             */
            private final BoundSql boundSql;

            private Delegate(MappedStatement mappedStatement, BoundSql boundSql) {
                this.mappedStatement = mappedStatement;
                this.boundSql = boundSql;
            }
        }
    }

    private BoundSql boundSql(String sql, List<String> properties) {
        List<ParameterMapping> mappings = new ArrayList<>();
        for (String property : properties) {
            mappings.add(new ParameterMapping.Builder(configuration, property, String.class).build());
        }
        return new BoundSql(configuration, sql, mappings, Map.of());
    }
}
