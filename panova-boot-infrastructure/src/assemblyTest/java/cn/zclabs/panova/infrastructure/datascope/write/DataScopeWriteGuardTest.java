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

package cn.zclabs.panova.infrastructure.datascope.write;

import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 写入前结构范围校验：批量归属只展开一次子树，任一行越权整批拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeWriteGuardTest {

    /**
     * 带归属人、组织、部门列的测试资源
     */
    private static final DataResourceMetadata RESOURCE = DataResourceMetadata.builder()
        .code("sales.order")
        .labelKey("销售订单")
        .tableName("sls_order")
        .entityType(Object.class)
        .ownerColumn("created_by")
        .orgColumn("org_id")
        .deptColumn("dept_id")
        .filterFields(List.of("billType"))
        .build();

    /**
     * 按资源编码返回测试资源
     */
    private final DataResourceRegistry registry = mock(DataResourceRegistry.class);

    /**
     * 提供 WRITE 规则与子树展开，用于统计展开次数
     */
    private final DataScopeRuntimeProvider runtimeProvider = mock(DataScopeRuntimeProvider.class);

    /**
     * 被测写入范围校验组件
     */
    private final DataScopeWriteGuard guard = new DataScopeWriteGuard(registry, runtimeProvider);

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void batchCreateExpandsEachSubtreeOnceRegardlessOfRowsAndRoles() {
        scopedUser(List.of(
            new DataScopeAssignment(DataScopeType.DEPT_AND_CHILD, List.of(), null),
            new DataScopeAssignment(DataScopeType.CUSTOM_DEPT, List.of(300L), null),
            new DataScopeAssignment(DataScopeType.SELF, List.of(), null)));
        when(runtimeProvider.expandDeptIds(anyCollection())).thenReturn(Set.of(200L, 201L, 300L));
        List<DataScopeWriteGuard.Ownership> rows = new ArrayList<>();
        LongStream.range(0, 5000).forEach(i -> rows.add(new DataScopeWriteGuard.Ownership(99L, 10L, i % 2 == 0 ? 201L : 300L)));
        rows.add(new DataScopeWriteGuard.Ownership(7L, 10L, 999L));

        assertDoesNotThrow(() -> guard.assertCreatable("sales.order", rows));

        verify(runtimeProvider, times(1)).listAssignments("sales.order", DataScopeAction.WRITE);
        verify(runtimeProvider, times(1)).expandDeptIds(Set.of(200L, 300L));
        verify(runtimeProvider, never()).expandOrgIds(anyCollection(), anyBoolean());
    }

    @Test
    void batchCreateRejectsWholeBatchWhenAnyRowIsOutside() {
        scopedUser(List.of(new DataScopeAssignment(DataScopeType.DEPT, List.of(), null)));
        List<DataScopeWriteGuard.Ownership> rows = List.of(
            new DataScopeWriteGuard.Ownership(7L, 10L, 200L),
            new DataScopeWriteGuard.Ownership(7L, 10L, 999L));

        BizException exception = assertThrows(BizException.class, () -> guard.assertCreatable("sales.order", rows));

        assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED, exception.getResultCode());
    }

    @Test
    void deptScopeAcceptsAnyMemberDepartment() {
        scopedUser(List.of(new DataScopeAssignment(DataScopeType.DEPT, List.of(), null)),
            List.of(10L), List.of(200L, 210L));

        assertDoesNotThrow(() -> guard.assertCreatable("sales.order", 99L, 10L, 210L));
    }

    @Test
    void childOrgExpandsAllMemberOrganizationsOnce() {
        scopedUser(List.of(
            new DataScopeAssignment(DataScopeType.CHILD_ORG, List.of(), null),
            new DataScopeAssignment(DataScopeType.SELF_AND_CHILD_ORG, List.of(), null)),
            List.of(10L, 11L), List.of(200L));
        when(runtimeProvider.expandOrgIds(anyCollection(), anyBoolean())).thenReturn(Set.of(12L));

        assertDoesNotThrow(() -> guard.assertCreatable("sales.order", 99L, 12L, 999L));
        assertThrows(BizException.class, () -> guard.assertCreatable("sales.order", 99L, 11L, 999L));

        verify(runtimeProvider, times(2)).expandOrgIds(Set.of(10L, 11L), false);
        verify(runtimeProvider, never()).expandOrgIds(anyCollection(), eq(true));
    }

    @Test
    void allScopeSkipsSubtreeExpansion() {
        scopedUser(List.of(
            new DataScopeAssignment(DataScopeType.DEPT_AND_CHILD, List.of(), null),
            new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));

        assertDoesNotThrow(() -> guard.assertCreatable("sales.order",
            List.of(new DataScopeWriteGuard.Ownership(null, null, null))));

        verify(runtimeProvider, never()).expandDeptIds(anyCollection());
    }

    @Test
    void customFilterWithoutFilterGrantsNothingLikeSqlCompiler() {
        scopedUser(List.of(new DataScopeAssignment(DataScopeType.CUSTOM_FILTER, List.of(), null)));

        assertThrows(BizException.class, () -> guard.assertCreatable("sales.order", 7L, 10L, 200L));
    }

    @Test
    void userWithoutSessionCannotWriteWorkspaceSpecificResource() {
        scopedUser(List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)));
        DataResourceMetadata tenantOnly = DataResourceMetadata.builder()
            .code("sales.order")
            .labelKey("销售订单")
            .tableName("sls_order")
            .entityType(Object.class)
            .ownerColumn("created_by")
            .workspace(WorkspaceType.TENANT)
            .build();
        when(registry.requireByCode("sales.order")).thenReturn(tenantOnly);

        // 用户已绑定但工作区未建立时拒绝写入，不查询角色规则
        BizException exception = assertThrows(BizException.class, () -> guard.assertCreatable("sales.order", 7L, 10L, 200L));
        assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED, exception.getResultCode());
        verify(runtimeProvider, never()).listAssignments(any(), any());

        UserContextHolder.set(UserContextHolder.peek().withSession(UserContext.Session.workspace(9L)));
        assertDoesNotThrow(() -> guard.assertCreatable("sales.order", 7L, 10L, 200L));
    }

    @Test
    void unscopedContextSkipsRuleLookup() {
        DataScopeContextHolder.set(DataScopeContext.unscoped());

        assertDoesNotThrow(() -> guard.assertCreatable("sales.order", 7L, 10L, 200L));

        verify(runtimeProvider, never()).listAssignments(any(), any());
    }

    /**
     * 当前用户 7，只属于组织 10、部门 200，在测试资源上持有给定 WRITE 规则
     *
     * @param assignments WRITE 规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void scopedUser(List<DataScopeAssignment> assignments) {
        scopedUser(assignments, List.of(10L), List.of(200L));
    }

    /**
     * 当前用户 7，属于给定的组织和部门，主组织和主部门取各自列表的第一项
     *
     * @param assignments WRITE 规则
     * @param orgIds 所属组织 ID
     * @param deptIds 所属部门 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private void scopedUser(List<DataScopeAssignment> assignments, List<Long> orgIds, List<Long> deptIds) {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        UserContextHolder.set(new UserContext(7L, "acct", "name", null, null,
            List.of(10L), List.of("R"), orgIds, orgIds.getFirst(), "org",
            deptIds, deptIds.getFirst(), "dept", List.of(),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        when(registry.requireByCode("sales.order")).thenReturn(RESOURCE);
        when(runtimeProvider.listAssignments(any(), any())).thenReturn(assignments);
    }
}
