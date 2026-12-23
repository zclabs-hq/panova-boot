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

package cn.zclabs.panova.infrastructure.datascope.compile;

import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import org.junit.jupiter.api.AfterEach;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlParameterMarker;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 范围编译：ALL 不写租户列，组织和部门类范围按用户所属的全部组织、部门计算，负责部门不退回主部门，角色内范围与筛选取 AND，角色之间取 OR
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class DataScopeCompilerTest {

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

    @Mock
    private DataScopeRuntimeProvider runtimeProvider;

    @Mock
    private ResourceFilterCompiler resourceFilterCompiler;

    /**
     * 真实授权筛选编译器读取的上限来源，未登记时使用代码默认值
     */
    @Mock
    private ObjectProvider<TableFilterLimitProvider> limitProvider;

    /**
     * 被测数据范围编译器，验证 SQL 条件与参数
     */
    private DataScopeCompiler compiler;

    @BeforeEach
    void setUp() {
        compiler = new DataScopeCompiler(runtimeProvider, resourceFilterCompiler);
    }

    @Test
    void allDoesNotTouchTenantColumn() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 1", unwrap(condition.sql()));
        assertFalse(condition.sql().toLowerCase().contains("tenant_id"));
        assertTrue(condition.params().isEmpty());
    }

    @Test
    void unsupportedFilterTypeIsNoneAtRuntime() {
        FilterExpression.Group filter = new FilterExpression.Group();
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        rule.setValue("STANDARD");
        filter.getChildren().add(rule);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), filter)));

        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");

        assertEquals("1 = 0", unwrap(condition.sql()));
        verify(resourceFilterCompiler, never()).compileResourceCondition(eq(METADATA), any(), any(), any());
    }

    @Test
    void customUserWithoutActiveMembersIsNone() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_USER, List.of(9L, 8L), null)));
        when(runtimeProvider.retainActiveTenantUsers(List.of(9L, 8L))).thenReturn(Set.of());
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 0", unwrap(condition.sql()));
    }

    @Test
    void managedDeptUsesPrincipalIdsNotPrimaryDept() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.MANAGED_DEPT_AND_CHILD, List.of(), null)));
        when(runtimeProvider.expandDeptIds(List.of(300L, 400L))).thenReturn(Set.of(300L, 400L));
        SqlCondition condition = compile(user(200L, List.of(300L, 400L)), METADATA, "so");
        assertTrue(condition.sql().contains("so.dept_id"));
        assertFalse(condition.sql().contains("200"));
        verify(runtimeProvider).expandDeptIds(List.of(300L, 400L));
        verify(runtimeProvider, never()).expandDeptIds(List.of(200L));
    }

    @Test
    void orgScopeCoversAllMemberOrganizations() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.ORG, List.of(), null)));
        SqlCondition condition = compile(memberOf(List.of(110L, 100L), List.of(200L)), METADATA, "so");
        assertEquals("so.org_id = ANY(" + SqlParameterMarker.at(0) + ")", unwrap(condition.sql()));
        assertEquals(List.of(100L, 110L), condition.params());
    }

    @Test
    void deptScopesCoverAllMemberDepartments() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.DEPT_AND_CHILD, List.of(), null)));
        when(runtimeProvider.expandDeptIds(List.of(200L, 210L))).thenReturn(Set.of(200L, 210L, 211L));
        SqlCondition condition = compile(memberOf(List.of(100L), List.of(210L, 200L)), METADATA, "so");
        assertEquals(List.of(200L, 210L, 211L), condition.params());
    }

    @Test
    void ownershipFilterUsesStructuralConditionOfSelectedType() {
        // 归属字段与角色直接选择该范围类型时一致，本部门及下级按用户所属的全部部门展开
        compiler = new DataScopeCompiler(runtimeProvider, new ResourceFilterCompiler(limitProvider));
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("DEPT");
        rule.setOperator(FilterOperator.EQ);
        rule.setValue("DEPT_AND_CHILD");
        FilterExpression.Group filter = new FilterExpression.Group();
        filter.setLogic(FilterExpression.Logic.AND);
        filter.getChildren().add(rule);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter)));
        when(runtimeProvider.expandDeptIds(List.of(200L, 210L))).thenReturn(Set.of(200L, 210L, 211L));

        SqlCondition condition = compile(memberOf(List.of(100L), List.of(210L, 200L)), METADATA, "so");

        assertTrue(condition.sql().contains("so.dept_id = ANY("));
        assertEquals(List.of(200L, 210L, 211L), condition.params());
    }

    @Test
    void childOrgExpandsAllMemberOrganizationsWithoutRoots() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CHILD_ORG, List.of(), null)));
        when(runtimeProvider.expandOrgIds(List.of(100L, 110L), false)).thenReturn(Set.of(120L));
        SqlCondition condition = compile(memberOf(List.of(100L, 110L), List.of(200L)), METADATA, "so");
        assertEquals(List.of(120L), condition.params());
    }

    @Test
    void emptyPrincipalDepartmentsIsNone() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.MANAGED_DEPT_AND_CHILD, List.of(), null)));
        when(runtimeProvider.expandDeptIds(List.of())).thenReturn(Set.of());
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 0", unwrap(condition.sql()));
    }

    @Test
    void customFilterWithoutExpressionIsNone() {
        FilterExpression.Group empty = new FilterExpression.Group();
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), empty)));
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 0", unwrap(condition.sql()));
    }

    @Test
    void multipleRolesOrBranchesAndNeverOrInsideBranch() {
        FilterExpression.Group filter = new FilterExpression.Group();
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        filter.getChildren().add(rule);
        // 角色 A 同时限制本部门及下级和单据类型，角色 B 仅限本人；角色内取交集，角色之间取并集
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.DEPT_AND_CHILD, List.of(), filter),
            new DataScopeAssignment(DataScopeType.SELF, List.of(), null)));
        when(runtimeProvider.expandDeptIds(List.of(200L))).thenReturn(Set.of(200L, 201L));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), eq(filter), any()))
            .thenReturn(new SqlCondition("so.bill_type = " + SqlParameterMarker.at(0),
                List.of("XX")));

        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");

        String sql = condition.sql();
        assertTrue(sql.contains("so.dept_id"));
        assertTrue(sql.contains("so.bill_type"));
        assertTrue(sql.contains("so.created_by"));
        assertTrue(sql.contains(" AND "));
        assertTrue(sql.contains(") OR ("));
        int andAt = sql.indexOf(" AND ");
        int orAt = sql.indexOf(" OR ");
        assertTrue(andAt >= 0 && orAt > andAt);
        assertFalse(sql.matches("(?s).*dept_id[^A]*OR[^A]*bill_type.*"));
    }

    @Test
    void customFilterNarrowsByBillType() {
        FilterExpression.Group filter = new FilterExpression.Group();
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        filter.getChildren().add(rule);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter)));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), eq(filter), any()))
            .thenReturn(new SqlCondition("so.bill_type = " + SqlParameterMarker.at(0),
                List.of("XX")));
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertTrue(condition.sql().contains("so.bill_type"));
        assertEquals(List.of("XX"), condition.params());
        assertFalse(condition.sql().toLowerCase().contains("tenant_id"));
    }

    @Test
    void selfUsesGivenUserNotAnotherActor() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.SELF, List.of(), null)));
        SqlCondition target = compile(user(99L, "target", 200L, List.of()), METADATA, "so");
        SqlCondition actor = compile(user(1L, "actor", 200L, List.of()), METADATA, "so");
        assertTrue(target.sql().contains("so.created_by"));
        assertEquals(List.of(99L), target.params());
        assertEquals(List.of(1L), actor.params());
        assertFalse(target.params().contains(1L));
    }

    @Test
    void customOrgEmptyExpansionIsNone() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_ORG, List.of(99L), null)));
        when(runtimeProvider.expandOrgIds(List.of(99L), true)).thenReturn(Set.of());
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 0", unwrap(condition.sql()));
    }

    @Test
    void multiRoleSameCustomDeptRootsExpandOnceAndDedupBranches() {
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null),
            new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null),
            new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(200L), null)));
        when(runtimeProvider.expandDeptIds(List.of(200L))).thenReturn(Set.of(200L, 201L));
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        verify(runtimeProvider, times(1)).expandDeptIds(List.of(200L));
        assertTrue(condition.sql().contains("so.dept_id"));
        assertFalse(condition.sql().contains(") OR ("), "完全相同分支应去重，保留并集语义");
        assertEquals(List.of(200L, 201L), condition.params());
    }

    @Test
    void multiRoleSameFilterCompilesAuthorizationOnce() {
        FilterExpression.Group filter = new FilterExpression.Group();
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        filter.getChildren().add(rule);
        FilterExpression.Group sameStructure = new FilterExpression.Group();
        FilterExpression.Rule sameRule = new FilterExpression.Rule();
        sameRule.setFieldKey("billType");
        sameStructure.getChildren().add(sameRule);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter),
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), sameStructure),
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter)));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), any(), any()))
            .thenReturn(new SqlCondition("so.bill_type = " + SqlParameterMarker.at(0),
                List.of("XX")));

        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");

        verify(resourceFilterCompiler, times(1))
            .compileResourceCondition(eq(METADATA), eq("so"), any(), any());
        assertEquals(List.of("XX"), condition.params());
        assertFalse(condition.sql().contains(") OR ("));
    }

    @Test
    void distinctRoleBranchesKeepUnionOrSemantics() {
        FilterExpression.Group filterA = new FilterExpression.Group();
        FilterExpression.Rule ruleA = new FilterExpression.Rule();
        ruleA.setFieldKey("billType");
        ruleA.setValue("A");
        filterA.getChildren().add(ruleA);

        FilterExpression.Group filterB = new FilterExpression.Group();
        FilterExpression.Rule ruleB = new FilterExpression.Rule();
        ruleB.setFieldKey("billType");
        ruleB.setValue("B");
        filterB.getChildren().add(ruleB);

        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ)).thenReturn(List.of(
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filterA),
            new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filterB)));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), eq(filterA), any()))
            .thenReturn(new SqlCondition("so.bill_type = " + SqlParameterMarker.at(0),
                List.of("A")));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), eq(filterB), any()))
            .thenReturn(new SqlCondition("so.bill_type = " + SqlParameterMarker.at(0),
                List.of("B")));

        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");

        verify(resourceFilterCompiler, times(2))
            .compileResourceCondition(eq(METADATA), eq("so"), any(), any());
        assertTrue(condition.sql().contains(") OR ("));
        assertEquals(List.of("A", "B"), condition.params());
    }

    @Test
    void vacantAuthorizationFilterCannotWidenScope() {
        FilterExpression.Group filter = new FilterExpression.Group();
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        filter.getChildren().add(rule);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), filter)));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), eq(filter), any()))
            .thenReturn(SqlCondition.noRows());
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 0", unwrap(condition.sql()));
    }

    @Test
    void structuralWithVacantFilterIsNone() {
        FilterExpression.Group filter = new FilterExpression.Group();
        FilterExpression.Rule rule = new FilterExpression.Rule();
        rule.setFieldKey("billType");
        filter.getChildren().add(rule);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.SELF, List.of(), filter)));
        when(resourceFilterCompiler.compileResourceCondition(eq(METADATA), eq("so"), eq(filter), any()))
            .thenReturn(SqlCondition.noRows());
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals("1 = 0", unwrap(condition.sql()));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        compiler.drainParameters();
    }

    @Test
    void missingUserCannotReadResource() {
        UserContextHolder.clear();
        assertEquals(SqlCondition.NO_ROWS_SQL, compiler.compile(METADATA, DataScopeAction.READ, "so").toString());
        assertTrue(compiler.drainParameters().isEmpty());
    }

    @Test
    void userWithoutSessionCannotReadWorkspaceSpecificResource() {
        DataResourceMetadata tenantOnly = new DataResourceMetadata("tenant.only", "租户资源", "tenant_only",
            Object.class, null, null, null, List.of(), WorkspaceType.TENANT);
        when(runtimeProvider.listAssignments(tenantOnly.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));

        // 用户已绑定但工作区未建立时按无行处理，不查询角色规则
        assertEquals(SqlCondition.NO_ROWS_SQL, unwrap(compile(user(200L, List.of()), tenantOnly, "t").sql()));
        verify(runtimeProvider, never()).listAssignments(tenantOnly.code(), DataScopeAction.READ);

        UserContext inTenant = user(200L, List.of()).withSession(UserContext.Session.workspace(9L));
        assertEquals("1 = 1", unwrap(compile(inTenant, tenantOnly, "t").sql()));
    }

    @Test
    void missingAssignmentsCannotReadResource() {
        SqlCondition condition = compile(user(200L, List.of()), METADATA, "so");
        assertEquals(SqlCondition.NO_ROWS_SQL, unwrap(condition.sql()));
    }

    @Test
    void readAndWriteUseSeparateAssignmentsAndStatementParameters() {
        UserContextHolder.set(user(200L, List.of()));
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.SELF, List.of(), null)));
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.WRITE))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.DEPT, List.of(), null)));
        compiler.beginStatement();
        String read = compiler.compile(METADATA, DataScopeAction.READ, "src").toString();
        String write = compiler.compile(METADATA, DataScopeAction.WRITE, "dst").toString();
        assertTrue(read.contains("src.created_by"));
        assertTrue(write.contains("dst.dept_id"));
        assertTrue(read.contains(SqlParameterMarker.at(0)));
        assertTrue(write.contains(SqlParameterMarker.at(1)));
        assertEquals(List.of(7L, 200L), flatten(compiler.drainParameters()));
        assertTrue(compiler.drainParameters().isEmpty());
    }

    @Test
    void idSetBindsSingleArrayParameterRegardlessOfSize() {
        Set<Long> deptIds = new java.util.LinkedHashSet<>();
        java.util.stream.LongStream.rangeClosed(1, 5000).forEach(deptIds::add);
        when(runtimeProvider.listAssignments(METADATA.code(), DataScopeAction.READ))
            .thenReturn(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(1L), null)));
        when(runtimeProvider.expandDeptIds(List.of(1L))).thenReturn(deptIds);
        UserContextHolder.set(user(200L, List.of()));
        compiler.beginStatement();

        String sql = compiler.compile(METADATA, DataScopeAction.READ, "so").toString();
        List<Object> params = compiler.drainParameters();

        assertEquals("so.dept_id = ANY(" + SqlParameterMarker.at(0) + ")", unwrap(sql));
        assertEquals(1, params.size());
        assertEquals(5000, ((Long[]) params.getFirst()).length);
    }

    private SqlCondition compile(UserContext user, DataResourceMetadata resource, String qualifier) {
        UserContextHolder.set(user);
        compiler.beginStatement();
        String sql = compiler.compile(resource, DataScopeAction.READ, qualifier).toString();
        return new SqlCondition(sql, flatten(compiler.drainParameters()));
    }

    /**
     * 把 ID 数组参数展开，便于按 ID 断言
     *
     * @param params 编译器参数
     * @return {@link List} 展开后的参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static List<Object> flatten(List<Object> params) {
        return params.stream()
            .flatMap(param -> param instanceof Object[] values ? java.util.Arrays.stream(values) : java.util.stream.Stream.of(param))
            .toList();
    }

    private static UserContext user(Long primaryDeptId, List<Long> principalDeptIds) {
        return user(7L, "acct", primaryDeptId, principalDeptIds);
    }

    private static UserContext user(Long userId, String account, Long primaryDeptId, List<Long> principalDeptIds) {
        return new UserContext(userId, account, "name", "nick", null,
            List.of(10L), List.of("R"), List.of(100L), 100L, "org",
            List.of(primaryDeptId), primaryDeptId, "deptA", principalDeptIds,
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }

    /**
     * 构造同时属于多个组织、部门的用户，主组织和主部门取各自列表的第一项
     *
     * @param orgIds 所属组织 ID
     * @param deptIds 所属部门 ID
     * @return {@link UserContext} 测试用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static UserContext memberOf(List<Long> orgIds, List<Long> deptIds) {
        return new UserContext(7L, "acct", "name", "nick", null,
            List.of(10L), List.of("R"), orgIds, orgIds.getFirst(), "org",
            deptIds, deptIds.getFirst(), "deptA", List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }

    private static String unwrap(String sql) {
        String trimmed = sql.trim();
        if (trimmed.startsWith("(") && trimmed.endsWith(")")) {
            return trimmed.substring(1, trimmed.length() - 1);
        }
        return trimmed;
    }
}
