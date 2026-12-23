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

package cn.zclabs.panova.modules.system.application.guard;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.enums.FieldPermissionLevel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionAuthorizer;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionRegistry;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleDataRule;
import cn.zclabs.panova.modules.system.domain.entity.SysRoleFieldRule;
import cn.zclabs.panova.modules.system.domain.repository.SysMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleDataRuleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleFieldRuleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.infrastructure.customfield.CustomFieldEntityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.fieldpermission.FieldPermissionCatalog;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

/**
 * 非工作区管理员只能授予自己已有的菜单权限
 * 同一资源和读写操作下，授予的数据范围须包含在操作者自身的范围内
 * 分配内置管理员角色要求操作者持有同名角色
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class RoleAssignGuardTest {

    /** 菜单仓储 */
    @Mock
    private SysMenuRepository sysMenuRepository;

    /** 角色仓储 */
    @Mock
    private SysRoleRepository sysRoleRepository;

    /** 角色菜单仓储 */
    @Mock
    private SysRoleMenuRepository sysRoleMenuRepository;

    /** 角色数据规则仓储 */
    @Mock
    private SysRoleDataRuleRepository sysRoleDataRuleRepository;

    /** 角色字段规则仓储 */
    @Mock
    private SysRoleFieldRuleRepository sysRoleFieldRuleRepository;

    /** 数据范围运行时提供者 */
    @Mock
    private DataScopeRuntimeProvider dataScopeRuntimeProvider;

    /** 字段权限判定器 */
    @Mock
    private FieldPermissionAuthorizer fieldPermissionAuthorizer;

    /** 被测授权校验器 */
    private RoleAssignGuard guard;

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void platformAdminAssignsEverything() {
        WorkspaceTestSupport.bindUser(user(1L, List.of(1L), List.of(RoleCode.PLATFORM_ADMIN.getCode())));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        SysRole custom = role(9L, "CUSTOM");
        when(sysRoleRepository.findByIds(List.of(9L))).thenReturn(List.of(custom));

        assertDoesNotThrow(() -> guard.assertMenusAssignable(Set.of(1L, 2L)));
        assertDoesNotThrow(() -> guard.assertRolesAssignable(List.of(9L)));
    }

    @Test
    void ordinaryUserCannotGrantMenuOutsideHisGrant() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        when(sysMenuRepository.findMenuIdsByUserId(7L)).thenReturn(Set.of(10L, 11L));
        when(sysRoleRepository.findById(5L)).thenReturn(role(5L, "CUSTOM"));

        assertThrows(BizException.class, () -> guard.assertMenusAssignable(Set.of(12L)));
        BizException outsideScope = assertThrows(BizException.class,
            () -> guard.assertRoleAdjustable(5L, List.of(12L)));
        assertEquals("system.role-menu.assign.exceed", outsideScope.getMessageKey());
        BizException mixedMenus = assertThrows(BizException.class,
            () -> guard.assertRoleAdjustable(5L, List.of(10L, 12L)));
        assertEquals("system.role-menu.assign.exceed", mixedMenus.getMessageKey());
        verify(sysRoleMenuRepository, never()).findMenuIdsByRoleIds(anyCollection());
    }

    @Test
    void ordinaryUserCanGrantOwnMenus() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        when(sysMenuRepository.findMenuIdsByUserId(7L)).thenReturn(Set.of(10L, 11L));
        SysRole target = role(5L, "CUSTOM");
        when(sysRoleRepository.findById(5L)).thenReturn(target);
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(5L))).thenReturn(List.of());

        assertDoesNotThrow(() -> guard.assertRoleAdjustable(5L, List.of(10L, 11L)));
    }

    @Test
    void roleAdjustmentReadsExistingMenusOnlyWhenMenuIdsAreOmitted() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        when(sysRoleRepository.findById(5L)).thenReturn(role(5L, "CUSTOM"));
        when(sysMenuRepository.findMenuIdsByUserId(7L)).thenReturn(Set.of(10L));
        when(sysRoleMenuRepository.findMenuIdsByRoleIds(List.of(5L))).thenReturn(Set.of(10L, 12L));

        BizException exception = assertThrows(BizException.class, () -> guard.assertRoleAdjustable(5L, null));
        assertEquals("system.role-menu.assign.exceed", exception.getMessageKey());

        assertDoesNotThrow(() -> guard.assertRoleAdjustable(5L, List.of()));
        verify(sysRoleMenuRepository).findMenuIdsByRoleIds(List.of(5L));
        verify(sysRoleDataRuleRepository).findByRoleIds(List.of(5L));
    }

    @Test
    void nonAdminCannotModifyOwnRole() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(5L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        SysRole target = role(5L, "IAM_ADMIN");
        when(sysRoleRepository.findById(5L)).thenReturn(target);

        assertThrows(BizException.class, () -> guard.assertRoleAdjustable(5L, List.of(10L)));
        BizException exception = assertThrows(BizException.class, () -> guard.assertRoleAdjustable(5L, List.of()));
        assertEquals("system.role.assign.held-role", exception.getMessageKey());
        verify(sysMenuRepository, never()).findMenuIdsByUserId(anyLong());
    }

    @Test
    void builtinAdminRoleRequiresSameRole() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        SysRole admin = role(9L, RoleCode.PLATFORM_ADMIN.getCode());
        when(sysRoleRepository.findByIds(List.of(9L))).thenReturn(List.of(admin));

        assertThrows(BizException.class, () -> guard.assertRolesAssignable(List.of(9L)));
    }

    @Test
    void builtinAdminRoleAssignableByHolder() {
        WorkspaceTestSupport.bindUser(user(1L, List.of(9L), List.of(RoleCode.PLATFORM_ADMIN.getCode())));
        WorkspaceTestSupport.enter(null);
        guard = newGuard();
        SysRole admin = role(9L, RoleCode.PLATFORM_ADMIN.getCode());
        when(sysRoleRepository.findByIds(List.of(9L))).thenReturn(List.of(admin));

        assertDoesNotThrow(() -> guard.assertRolesAssignable(List.of(9L)));
    }

    @Test
    void tenantAdminUnrestrictedInTenantWorkspace() {
        WorkspaceTestSupport.bindUser(user(8L, List.of(4L), List.of(RoleCode.TENANT_ADMIN.getCode())));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        SysRole target = role(5L, "SALES_VIEWER");
        when(sysRoleRepository.findById(5L)).thenReturn(target);

        assertDoesNotThrow(() -> guard.assertMenusAssignable(Set.of(99L)));
        assertDoesNotThrow(() -> guard.assertRoleAdjustable(5L, List.of(99L)));
    }

    @Test
    void scopeWiderThanOperatorRejected() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        SysRoleDataRule operatorRule = rule(3L, "sales.order", "READ", DataScopeType.CUSTOM_DEPT, "[100,101]");
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(3L)))
            .thenReturn(List.of(operatorRule));
        when(dataScopeRuntimeProvider.expandDeptIds(List.of(100L, 101L))).thenReturn(Set.of(100L, 101L));
        when(dataScopeRuntimeProvider.expandDeptIds(List.of(200L))).thenReturn(Set.of(200L));

        assertThrows(BizException.class,
            () -> guard.assertScopeNotExceeding("sales.order", "READ", DataScopeType.CUSTOM_DEPT, List.of(200L), guard.operatorRules()));
        assertDoesNotThrow(
            () -> guard.assertScopeNotExceeding("sales.order", "READ", DataScopeType.CUSTOM_DEPT, List.of(100L), guard.operatorRules()));
    }

    @Test
    void allScopeRequiresAllCoverage() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        SysRoleDataRule operatorRule = rule(3L, "sales.order", "READ", DataScopeType.ALL, null);
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(3L)))
            .thenReturn(List.of(operatorRule));

        assertDoesNotThrow(
            () -> guard.assertScopeNotExceeding("sales.order", "READ", DataScopeType.ALL, List.of(), guard.operatorRules()));
    }

    @Test
    void submittingAllWhenOperatorHasNarrowScopeIsRejected() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        SysRoleDataRule operatorRule = rule(3L, "sales.order", "READ", DataScopeType.CUSTOM_DEPT, "[100]");
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(3L)))
            .thenReturn(List.of(operatorRule));
        when(dataScopeRuntimeProvider.expandDeptIds(List.of(100L))).thenReturn(Set.of(100L));

        assertThrows(BizException.class,
            () -> guard.assertScopeNotExceeding("sales.order", "READ", DataScopeType.ALL, List.of(), guard.operatorRules()));
    }

    @Test
    void noRoleRuleMeansNoCoverage() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN"), List.of(1L), List.of()));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(3L)))
            .thenReturn(List.of());
        when(dataScopeRuntimeProvider.expandDeptIds(List.of(1L))).thenReturn(Set.of(1L));

        assertThrows(BizException.class,
            () -> guard.assertScopeNotExceeding("sales.order", "READ", DataScopeType.CUSTOM_DEPT, List.of(1L), guard.operatorRules()));
    }

    @Test
    void roleGrantingNoRowsSkipsOperatorRuleLookup() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        when(sysRoleRepository.findById(5L)).thenReturn(role(5L, "SALES_VIEWER"));
        when(sysMenuRepository.findMenuIdsByUserId(7L)).thenReturn(Set.of(10L));
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(5L)))
            .thenReturn(List.of(rule(5L, "sales.order", "READ", DataScopeType.NONE, null)));

        guard.assertRoleAdjustable(5L, List.of());
        verify(sysRoleDataRuleRepository, never()).findByRoleIds(List.of(3L));
    }

    @Test
    void roleWithWiderScopeCannotBeAssigned() {
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard();
        SysRole target = role(5L, "SALES_VIEWER");
        SysRoleDataRule targetRule = rule(5L, "sales.order", "READ", DataScopeType.ALL, null);
        when(sysRoleRepository.findByIds(List.of(5L))).thenReturn(List.of(target));
        when(sysRoleRepository.findById(5L)).thenReturn(target);
        when(sysRoleMenuRepository.findMenuIdsByRoleIds(List.of(5L))).thenReturn(Set.of(10L));
        when(sysMenuRepository.findMenuIdsByUserId(7L)).thenReturn(Set.of(10L));
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(5L))).thenReturn(List.of(targetRule));
        SysRoleDataRule operatorRule = rule(3L, "sales.order", "READ", DataScopeType.CUSTOM_DEPT, "[100]");
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(3L)))
            .thenReturn(List.of(operatorRule));
        when(dataScopeRuntimeProvider.expandDeptIds(List.of(100L))).thenReturn(Set.of(100L));

        assertThrows(BizException.class, () -> guard.assertRolesAssignable(List.of(5L)));
        BizException exception = assertThrows(BizException.class, () -> guard.assertRoleAdjustable(5L, List.of()));
        assertEquals("system.role.assign.scope-exceed", exception.getMessageKey());
    }

    @Test
    void roleWithWiderFieldPermissionCannotBeAssignedByNonAdmin() {
        FieldPermissionRegistry registry = new FieldPermissionRegistry(List.of(FixtureFieldResourceVO.class));
        WorkspaceTestSupport.bindUser(user(7L, List.of(3L), List.of("IAM_ADMIN")));
        WorkspaceTestSupport.enter(2L);
        guard = newGuard(registry);

        SysRole target = role(5L, "SALES_VIEWER");
        when(sysRoleRepository.findByIds(List.of(5L))).thenReturn(List.of(target));
        when(sysRoleRepository.findById(5L)).thenReturn(target);
        when(sysRoleMenuRepository.findMenuIdsByRoleIds(List.of(5L))).thenReturn(Set.of(10L));
        when(sysMenuRepository.findMenuIdsByUserId(7L)).thenReturn(Set.of(10L));
        when(sysRoleDataRuleRepository.findByRoleIds(List.of(5L))).thenReturn(List.of());
        when(fieldPermissionAuthorizer.getResourceLevels("test.role-assign-guard")).thenReturn(Map.of(
            "amount", FieldPermissionLevel.READ_ONLY,
            "status", FieldPermissionLevel.READ_ONLY));

        // 未配置字段规则时 amount 默认为 EDITABLE，超出操作者 READ_ONLY 级别被拒绝
        when(sysRoleFieldRuleRepository.findByRoleIds(List.of(5L))).thenReturn(List.of());
        BizException assignRejected = assertThrows(BizException.class, () -> guard.assertRolesAssignable(List.of(5L)));
        assertEquals("system.role-field-rule.exceeds-holder", assignRejected.getMessageKey());
        BizException adjustRejected = assertThrows(BizException.class,
            () -> guard.assertRoleAdjustable(5L, List.of()));
        assertEquals("system.role-field-rule.exceeds-holder", adjustRejected.getMessageKey());

        // 将目标角色 amount 收紧至 READ_ONLY 后可分配与调整
        when(sysRoleFieldRuleRepository.findByRoleIds(List.of(5L)))
            .thenReturn(List.of(SysRoleFieldRule.of(5L, "test.role-assign-guard", "amount", "READ_ONLY")));
        assertDoesNotThrow(() -> guard.assertRolesAssignable(List.of(5L)));
        assertDoesNotThrow(() -> guard.assertRoleAdjustable(5L, List.of()));

        // 操作者只能查看金额，也可以授予看不到金额的角色
        when(sysRoleFieldRuleRepository.findByRoleIds(List.of(5L)))
            .thenReturn(List.of(SysRoleFieldRule.of(5L, "test.role-assign-guard", "amount", "HIDDEN")));
        assertDoesNotThrow(() -> guard.assertRolesAssignable(List.of(5L)));
    }

    private RoleAssignGuard newGuard() {
        return newGuard(new FieldPermissionRegistry(List.of()));
    }

    private RoleAssignGuard newGuard(FieldPermissionRegistry registry) {
        FieldPermissionCatalog catalog = new FieldPermissionCatalog(
            registry, new CustomFieldEntityRegistry(List.of()),
            mock(cn.zclabs.panova.modules.system.domain.repository.SysCustomFieldDefRepository.class));
        return new RoleAssignGuard(sysMenuRepository, sysRoleRepository, sysRoleMenuRepository,
            sysRoleDataRuleRepository, sysRoleFieldRuleRepository, dataScopeRuntimeProvider,
            fieldPermissionAuthorizer, catalog);
    }

    /**
     * 测试用字段权限资源夹具
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @FieldPermissionResource(resourceCode = "test.role-assign-guard", labelKey = "data-resource.sales.order")
    private static final class FixtureFieldResourceVO {

        /** 可编辑金额字段 */
        @FieldProtected(labelKey = "sales.order.export.amount")
        private String amount;

        /** 只读状态字段 */
        @FieldProtected(labelKey = "sales.order.export.status", editable = false)
        private String status;
    }

    private static UserContext user(Long id, List<Long> roleIds, List<String> roleCodes) {
        return user(id, roleIds, roleCodes, List.of(), List.of());
    }

    private static UserContext user(Long id, List<Long> roleIds, List<String> roleCodes,
                                    List<Long> orgIds, List<Long> deptIds) {
        return UserContext.builder()
            .userId(id)
            .account("test")
            .realName("test")
            .roleIds(roleIds)
            .roleCodes(roleCodes)
            .orgIds(orgIds)
            .deptIds(deptIds)
            .principalDeptIds(List.of())
            .timeZone(TimeZones.DEFAULT_ID)
            .build();
    }

    private static SysRole role(Long id, String code) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setCode(code);
        return role;
    }

    private static SysRoleDataRule rule(Long roleId, String resource, String action, DataScopeType type, String ids) {
        SysRoleDataRule rule = SysRoleDataRule.of(roleId, resource, action, type.name(), ids, null);
        return rule;
    }
}
