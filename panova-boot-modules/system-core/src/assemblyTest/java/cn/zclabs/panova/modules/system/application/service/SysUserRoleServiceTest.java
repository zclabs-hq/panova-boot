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

package cn.zclabs.panova.modules.system.application.service;

import com.baomidou.mybatisplus.core.incrementer.IdentifierGenerator;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.application.guard.RoleAssignGuard;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.application.guard.UserGuard;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUserRole;
import cn.zclabs.panova.modules.system.domain.enums.RoleUserAssignType;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRoleRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Set;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.spy;

/**
 * 角色用户分配在事务提交后统一清除用户缓存，提交前和回滚时不清除，无事务时立即清除
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysUserRoleServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysUserRoleRepository sysUserRoleRepository;

    @Mock
    private SysRoleService sysRoleService;

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private UserGuard userGuard;

    @Mock
    private TenantMemberGuard tenantMemberGuard;

    @Mock
    private RoleAssignGuard roleAssignGuard;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private IdentifierGenerator identifierGenerator;

    @InjectMocks
    private SysUserRoleService sysUserRoleService;

    @Test
    void bindingMissingUserPreservesExistingBehavior() {
        SysUserRoleService service = new SysUserRoleService(operationLogRecorder, sysUserRepository,
            sysUserRoleRepository, sysRoleService, roleAssignGuard, tenantMemberGuard, userGuard,
            identifierGenerator, userContextCache);

        service.assignRoleUsers(9L, List.of(42L), RoleUserAssignType.BIND);

        verify(sysUserRoleRepository).saveAll(argThat(roles -> {
            assertThat(roles).extracting(SysUserRole::getUserId).containsExactly(42L);
            return true;
        }));
    }

    @AfterEach
    void clearTx() {
        UserContextHolder.clear();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
    }

    @Test
    void batchAssignmentRejectsProtectedAdmin() {
        UserGuard guard = spy(new UserGuard());
        doReturn(false).when(guard).isCurrentAdminAccount();
        SysUserRoleService service = new SysUserRoleService(operationLogRecorder, sysUserRepository,
            sysUserRoleRepository, sysRoleService, roleAssignGuard, tenantMemberGuard, guard,
            identifierGenerator, userContextCache);
        when(sysUserRepository.findByIds(Set.of(42L))).thenReturn(List.of(user(42L, "admin")));

        assertThatThrownBy(() -> service.assignRoleUsers(9L, List.of(42L), RoleUserAssignType.BIND))
            .isInstanceOf(BizException.class);
        assertThatThrownBy(() -> service.assignRoleUsers(9L, List.of(42L), RoleUserAssignType.UNBIND))
            .isInstanceOf(BizException.class);
        verify(sysUserRoleRepository, never()).saveAll(anyList());
        verify(sysUserRoleRepository, never()).removeByRoleIdAndUserIds(eq(9L), anyCollection());
    }

    @Test
    void platformRoleAssignmentRejectsMissingUser() {
        WorkspaceTestSupport.enter(null);

        assertThatThrownBy(() -> sysUserRoleService.replacePlatformRoles(42L, List.of(9L), 0))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.user.not-found"));
        verify(sysUserRoleRepository, never()).saveAll(anyList());
    }

    @Test
    void assignUnbindEvictsOnlyAfterCommit() {
        beginActiveTransaction();
        when(sysRoleService.getCurrentContextRoleTenantId(9L)).thenReturn(10L);

        sysUserRoleService.assignRoleUsers(9L, List.of(42L), RoleUserAssignType.UNBIND);

        verify(sysUserRoleRepository).removeByRoleIdAndUserIds(eq(9L), eq(Set.of(42L)));
        verify(userContextCache, never()).evict(anyCollection(), any());
        fireAfterCommit();
        verify(userContextCache).evict(Set.of(42L), 10L);
    }

    @Test
    void assignUnbindRollbackDoesNotEvict() {
        beginActiveTransaction();
        when(sysRoleService.getCurrentContextRoleTenantId(9L)).thenReturn(null);

        sysUserRoleService.assignRoleUsers(9L, List.of(42L), RoleUserAssignType.UNBIND);

        fireRollback();
        verify(userContextCache, never()).evict(anyCollection(), any());
        verify(sysUserRoleRepository).removeByRoleIdAndUserIds(eq(9L), eq(Set.of(42L)));
    }

    @Test
    void assignUnbindWithoutTransactionEvictsImmediately() {
        when(sysRoleService.getCurrentContextRoleTenantId(9L)).thenReturn(null);

        sysUserRoleService.assignRoleUsers(9L, List.of(42L), RoleUserAssignType.UNBIND);

        verify(userContextCache).evict(Set.of(42L), null);
    }

    @Test
    void hasPlatformRoleDelegatesToPrivilegedPlatformRoleCheck() {
        when(sysRoleService.existsPlatformRoleByUserId(42L)).thenReturn(true);
        when(sysRoleService.existsPlatformRoleByUserId(43L)).thenReturn(false);

        assertThat(sysUserRoleService.hasPlatformRole(42L)).isTrue();
        assertThat(sysUserRoleService.hasPlatformRole(43L)).isFalse();
        verify(sysRoleService).existsPlatformRoleByUserId(42L);
        verify(sysRoleService).existsPlatformRoleByUserId(43L);
    }

    private static void beginActiveTransaction() {
        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
    }

    private static void fireAfterCommit() {
        for (TransactionSynchronization sync : List.copyOf(TransactionSynchronizationManager.getSynchronizations())) {
            sync.afterCommit();
        }
    }

    private static void fireRollback() {
        for (TransactionSynchronization sync : List.copyOf(TransactionSynchronizationManager.getSynchronizations())) {
            sync.afterCompletion(TransactionSynchronization.STATUS_ROLLED_BACK);
        }
    }

    private static SysUser user(Long id, String account) {
        SysUser user = new SysUser();
        user.setId(id);
        user.setAccount(account);
        return user;
    }
}
