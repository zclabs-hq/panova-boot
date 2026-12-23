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
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.modules.system.api.enums.RoleCode;
import cn.zclabs.panova.modules.system.application.assembler.SysRoleAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysRole;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleMenuRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.SysRoleOwnership;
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

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 角色停用：提交前不撤销会话；提交后撤销；回滚不撤销；并发修改未写入时报错且不登记提交回调
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(MockitoExtension.class)
class SysRoleServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysRoleAssembler sysRoleAssembler;

    @Mock
    private SysRoleRepository sysRoleRepository;

    @Mock
    private SysRoleMenuRepository sysRoleMenuRepository;

    @Mock
    private SessionRevocationManager sessionRevocationManager;

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private IdentifierGenerator identifierGenerator;

    @InjectMocks
    private SysRoleService sysRoleService;

    @AfterEach
    void clearTx() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.setActualTransactionActive(false);
        }
        UserContextHolder.clear();
    }

    @Test
    void isBuiltinAdminRoleChecksWorkspaceAdminWithSingleOwnershipQuery() {
        WorkspaceTestSupport.enter(null);
        when(sysRoleRepository.findOwnershipsByIds(List.of(1L)))
            .thenReturn(List.of(new SysRoleOwnership(1L, null, RoleCode.PLATFORM_ADMIN.getCode())));
        when(sysRoleRepository.findOwnershipsByIds(List.of(2L)))
            .thenReturn(List.of(new SysRoleOwnership(2L, null, RoleCode.TENANT_ADMIN.getCode())));

        assertThat(sysRoleService.isBuiltinAdminRole(1L)).isTrue();
        assertThat(sysRoleService.isBuiltinAdminRole(2L)).isFalse();
        verify(sysRoleRepository, never()).findById(any());

        WorkspaceTestSupport.enter(9L);
        when(sysRoleRepository.findOwnershipsByIds(List.of(3L)))
            .thenReturn(List.of(new SysRoleOwnership(3L, 9L, RoleCode.TENANT_ADMIN.getCode())));
        assertThat(sysRoleService.isBuiltinAdminRole(3L)).isTrue();
        when(sysRoleRepository.findOwnershipsByIds(List.of(4L)))
            .thenReturn(List.of(new SysRoleOwnership(4L, 10L, RoleCode.TENANT_ADMIN.getCode())));
        assertThatThrownBy(() -> sysRoleService.isBuiltinAdminRole(4L))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.role.workspace.denied"));
        verify(sysRoleRepository, never()).findById(any());
    }

    @Test
    void requireCurrentContextRoleUsesOrdinaryReadAndRejectsMissingOrCrossWorkspaceRole() {
        WorkspaceTestSupport.enter(null);
        SysRole role = role(8L, 1);
        when(sysRoleRepository.findOwnershipsByIds(List.of(8L)))
            .thenReturn(List.of(new SysRoleOwnership(8L, null, "OPERATOR")));
        when(sysRoleRepository.findById(8L)).thenReturn(role);
        assertThat(sysRoleService.requireCurrentContextRole(8L)).isSameAs(role);

        when(sysRoleRepository.findOwnershipsByIds(List.of(99L))).thenReturn(List.of());
        assertThatThrownBy(() -> sysRoleService.requireCurrentContextRole(99L))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.NOT_FOUND));
    }

    @Test
    void updateStatusDisableRevokesOnlyAfterCommit() {
        beginActiveTransaction();
        SysRole role = role(5L, 1);
        when(sysRoleRepository.findById(5L)).thenReturn(role);
        when(sysRoleRepository.update(role)).thenReturn(true);
        when(sysRoleRepository.findAllocatedUserIdsByRoleIds(List.of(5L))).thenReturn(Set.of(42L));

        sysRoleService.updateStatus(5L, 0);

        verify(sysRoleRepository).update(role);
        verify(sessionRevocationManager, never()).revokeUserSessions(anyCollection());
        fireAfterCommit();
        verify(sessionRevocationManager).revokeUserSessions(Set.of(42L));
    }

    @Test
    void updateStatusDisableRollbackDoesNotRevokeSessions() {
        beginActiveTransaction();
        SysRole role = role(5L, 1);
        when(sysRoleRepository.findById(5L)).thenReturn(role);
        when(sysRoleRepository.update(role)).thenReturn(true);
        when(sysRoleRepository.findAllocatedUserIdsByRoleIds(List.of(5L))).thenReturn(Set.of(42L));

        sysRoleService.updateStatus(5L, 0);

        fireRollback();
        verify(sessionRevocationManager, never()).revokeUserSessions(anyCollection());
        verify(sysRoleRepository).update(role);
    }

    @Test
    void updateStatusConflictFailsWithoutRegisteringCallbacks() {
        beginActiveTransaction();
        SysRole role = role(5L, 1);
        when(sysRoleRepository.findById(5L)).thenReturn(role);
        when(sysRoleRepository.update(role)).thenReturn(false);

        assertThatThrownBy(() -> sysRoleService.updateStatus(5L, 0))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.CONCURRENT_UPDATE));

        assertThat(TransactionSynchronizationManager.getSynchronizations()).isEmpty();
        verify(sysRoleRepository, never()).findAllocatedUserIdsByRoleIds(anyCollection());
        verifyNoInteractions(sessionRevocationManager, userContextCache);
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

    private static SysRole role(Long id, Integer status) {
        SysRole role = new SysRole();
        role.setId(id);
        role.setStatus(status);
        return role;
    }
}
