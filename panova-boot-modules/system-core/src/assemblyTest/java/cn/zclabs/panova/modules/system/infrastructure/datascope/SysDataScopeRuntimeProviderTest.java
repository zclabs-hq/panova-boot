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

package cn.zclabs.panova.modules.system.infrastructure.datascope;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.datascope.DataScopeAction;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeAssignment;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.repository.SysDeptRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysOrgRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.DataScopeRuleCache;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 运行时范围：格式错误的 JSON、错误节点或未知类型均按 NONE 处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysDataScopeRuntimeProviderTest {

    @Mock
    private DataScopeRuleCache dataScopeRuleCache;

    @Mock
    private SysOrgRepository sysOrgRepository;

    @Mock
    private SysDeptRepository sysDeptRepository;

    @Mock
    private SysTenantUserRepository sysTenantUserRepository;

    /**
     * 被测数据权限运行时提供者
     */
    private SysDataScopeRuntimeProvider provider;

    @BeforeEach
    void setUp() {
        provider = new SysDataScopeRuntimeProvider(dataScopeRuleCache, sysDeptRepository, sysOrgRepository,
            sysTenantUserRepository);
        WorkspaceTestSupport.bindUser(new UserContext(99L, "target", "name", "nick", null,
            List.of(2L), List.of("SALES"), List.of(100L), 100L, "org",
            List.of(200L), 200L, "deptA", List.of(300L),
            List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void platformAdministratorReceivesBuiltinReadAndWriteWithoutStoredGrants() {
        setPlatformAdmin();
        WorkspaceTestSupport.enter(null);
        for (DataScopeAction action : DataScopeAction.values()) {
            List<DataScopeAssignment> scope = provider.listAssignments("job.executor", action);
            assertEquals(List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)), scope);
        }
        verifyNoInteractions(dataScopeRuleCache);
    }

    @Test
    void builtinScopeDoesNotUseOrPolluteTheRequestRuleCache() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        WorkspaceTestSupport.enter(null);
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "NONE", null, null)));
        UserContext ordinary = UserContextHolder.require();
        assertEquals(DataScopeType.NONE, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());

        setPlatformAdmin();
        assertEquals(DataScopeType.ALL, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());

        WorkspaceTestSupport.bindUser(ordinary);
        assertEquals(DataScopeType.NONE, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());
        verify(dataScopeRuleCache, times(1)).list(List.of(2L), "sales.order", "READ");
    }

    @Test
    void tenantAndUnboundContextsNeverInheritPlatformAdministratorScope() {
        setPlatformAdmin();
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "SELF", null, null)));
        WorkspaceTestSupport.enter(9L);
        assertEquals(DataScopeType.SELF, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());
        // 用户已绑定但没有会话，视为工作区未建立，不能落到平台管理员的内置范围
        UserContextHolder.set(UserContextHolder.peek().withSession(null));
        assertEquals(DataScopeType.SELF, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());
    }

    @Test
    void tenantAdministratorReceivesBuiltinScopeOnlyInsideTheTenantWorkspace() {
        WorkspaceTestSupport.bindUser(new UserContext(99L, "target", "name", "nick", null,
            List.of(2L), List.of("TENANT_ADMIN"), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(9L);
        for (DataScopeAction action : DataScopeAction.values()) {
            assertEquals(List.of(new DataScopeAssignment(DataScopeType.ALL, List.of(), null)),
                provider.listAssignments("system.file", action));
        }
        verifyNoInteractions(dataScopeRuleCache);

        WorkspaceTestSupport.enter(null);
        when(dataScopeRuleCache.list(List.of(2L), "system.file", "READ")).thenReturn(List.of());
        assertTrue(provider.listAssignments("system.file", DataScopeAction.READ).isEmpty());
    }

    @Test
    void ordinaryPlatformRoleStillNeedsAnExplicitRule() {
        WorkspaceTestSupport.enter(null);
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ")).thenReturn(List.of());
        assertTrue(provider.listAssignments("sales.order", DataScopeAction.READ).isEmpty());
    }

    @Test
    void absentUserCannotObtainBuiltinScope() {
        UserContextHolder.clear();
        assertTrue(provider.listAssignments("job.executor", DataScopeAction.READ).isEmpty());
        verifyNoInteractions(dataScopeRuleCache);
    }

    /**
     * 保持用户与角色 ID，切换为服务端解析出的平台管理员角色
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-22
     */
    private static void setPlatformAdmin() {
        WorkspaceTestSupport.bindUser(new UserContext(99L, "target", "name", "nick", null,
            List.of(2L), List.of("PLATFORM_ADMIN"), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
    }

    @Test
    void requestCacheSeparatesActionWorkspaceAndChangedRoles() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        WorkspaceTestSupport.enter(10L);
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ")).thenReturn(List.of());
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "WRITE")).thenReturn(List.of());
        when(dataScopeRuleCache.list(List.of(3L), "sales.order", "READ")).thenReturn(List.of());

        provider.listAssignments("sales.order", DataScopeAction.READ);
        provider.listAssignments("sales.order", DataScopeAction.READ);
        provider.listAssignments("sales.order", DataScopeAction.WRITE);
        verify(dataScopeRuleCache, times(1)).list(List.of(2L), "sales.order", "READ");
        verify(dataScopeRuleCache, times(1)).list(List.of(2L), "sales.order", "WRITE");

        WorkspaceTestSupport.enter(20L);
        provider.listAssignments("sales.order", DataScopeAction.READ);
        WorkspaceTestSupport.bindUser(new UserContext(99L, "target", "name", "nick", null,
            List.of(3L), List.of("SALES"), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        provider.listAssignments("sales.order", DataScopeAction.READ);

        verify(dataScopeRuleCache, times(2)).list(List.of(2L), "sales.order", "READ");
        verify(dataScopeRuleCache, times(1)).list(List.of(3L), "sales.order", "READ");
    }

    @Test
    void requestCacheReusesSubtreeExpansionPerWorkspace() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        WorkspaceTestSupport.enter(10L);
        when(sysDeptRepository.findEnabledSubtreeIds(List.of(200L, 300L), true, true)).thenReturn(Set.of(200L, 201L, 300L));

        assertEquals(Set.of(200L, 201L, 300L), provider.expandDeptIds(List.of(300L, 200L)));
        assertEquals(Set.of(200L, 201L, 300L), provider.expandDeptIds(List.of(200L, 300L, 200L)));
        verify(sysDeptRepository, times(1)).findEnabledSubtreeIds(List.of(200L, 300L), true, true);

        WorkspaceTestSupport.enter(20L);
        provider.expandDeptIds(List.of(200L, 300L));
        verify(sysDeptRepository, times(2)).findEnabledSubtreeIds(List.of(200L, 300L), true, true);
    }

    @Test
    void unboundWorkspaceDoesNotShareExpansionWithPlatform() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        when(sysDeptRepository.findEnabledSubtreeIds(List.of(200L), true, true)).thenReturn(Set.of(200L));

        // 未绑定用户和用户没有会话都按工作区未建立缓存，与平台会话的结果分开
        UserContextHolder.clear();
        provider.expandDeptIds(List.of(200L));
        UserContextHolder.set(UserContext.ofSystem().withSession(null));
        provider.expandDeptIds(List.of(200L));
        verify(sysDeptRepository, times(1)).findEnabledSubtreeIds(List.of(200L), true, true);

        WorkspaceTestSupport.enter(null);
        provider.expandDeptIds(List.of(200L));
        verify(sysDeptRepository, times(2)).findEnabledSubtreeIds(List.of(200L), true, true);
    }

    @Test
    void subtreeExpansionWithoutRequestIsNotShared() {
        WorkspaceTestSupport.enter(10L);
        when(sysOrgRepository.findEnabledSubtreeIds(List.of(100L), false, true)).thenReturn(Set.of(101L));

        provider.expandOrgIds(List.of(100L), false);
        provider.expandOrgIds(List.of(100L), false);

        verify(sysOrgRepository, times(2)).findEnabledSubtreeIds(List.of(100L), false, true);
    }

    @Test
    void listAssignmentsUsesHolderUserRoles() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "SELF", null, null)));
        provider.listAssignments("sales.order", DataScopeAction.READ);
        verify(dataScopeRuleCache).list(List.of(2L), "sales.order", "READ");
        verify(dataScopeRuleCache, never()).list(eq(List.of(1L)), eq("sales.order"), eq("READ"));
    }

    @Test
    void malformedIdsConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "CUSTOM_DEPT", "{bad", null)));
        List<DataScopeAssignment> assignments = provider.listAssignments("sales.order", DataScopeAction.READ);
        assertEquals(1, assignments.size());
        assertEquals(DataScopeType.NONE, assignments.getFirst().type());
        assertTrue(assignments.getFirst().ids().isEmpty());
    }

    @Test
    void idsWrongNodeTypeConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "CUSTOM_DEPT", "{\"a\":1}", null)));
        assertEquals(DataScopeType.NONE, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());
    }

    @Test
    void idsContainingNullConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "CUSTOM_DEPT", "[null]", null)));
        DataScopeAssignment assignment = provider.listAssignments("sales.order", DataScopeAction.READ).getFirst();
        assertEquals(DataScopeType.NONE, assignment.type());
        assertTrue(assignment.ids().isEmpty());
    }

    @Test
    void stringIdsConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "CUSTOM_DEPT", "[\"123\"]", null)));
        DataScopeAssignment assignment = provider.listAssignments("sales.order", DataScopeAction.READ).getFirst();
        assertEquals(DataScopeType.NONE, assignment.type());
        assertTrue(assignment.ids().isEmpty());
    }

    @Test
    void filterMalformedConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "SELF", null, "{bad-filter")));
        assertEquals(DataScopeType.NONE, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());
    }

    @Test
    void filterWrongNodeTypeConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "SELF", null, "{\"nodeType\":\"RULE\",\"field\":\"billType\",\"operator\":\"EQ\",\"value\":\"X\"}")));
        DataScopeAssignment assignment = provider.listAssignments("sales.order", DataScopeAction.READ).getFirst();
        assertEquals(DataScopeType.NONE, assignment.type());
    }

    @Test
    void unknownDataScopeTypeConvergeToNone() {
        when(dataScopeRuleCache.list(List.of(2L), "sales.order", "READ"))
            .thenReturn(List.of(SysRoleDataRule.of(2L, "sales.order", "READ", "NOT_A_REAL_TYPE", "[]", null)));
        assertEquals(DataScopeType.NONE, provider.listAssignments("sales.order", DataScopeAction.READ).getFirst().type());
    }
}
