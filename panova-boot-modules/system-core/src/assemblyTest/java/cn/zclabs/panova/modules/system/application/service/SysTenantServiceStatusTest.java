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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 变更租户状态和删除已归档租户都要求处于平台工作区
 * 停用或归档提交后撤销租户登录会话，并终止目标在该租户的代入会话
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@ExtendWith(MockitoExtension.class)
class SysTenantServiceStatusTest {

    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    @Mock
    private SysTenantRepository sysTenantRepository;

    @Mock
    private SysImpersonationSessionService sysImpersonationSessionService;

    @Mock
    private SysLoginSessionService sysLoginSessionService;

    @InjectMocks
    private SysTenantService sysTenantService;

    @AfterEach
    void clearContext() {
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
        TransactionSynchronizationManager.setActualTransactionActive(false);
        UserContextHolder.clear();
    }

    @Test
    void tenantWorkspaceCannotUpdateStatus() {
        WorkspaceTestSupport.enter(1L);

        assertThatThrownBy(() -> sysTenantService.updateStatus(10L, 0, 0)).isInstanceOf(BizException.class);

        verifyNoInteractions(sysTenantRepository, sysLoginSessionService, sysImpersonationSessionService);
    }

    @Test
    void tenantWorkspaceCannotRemoveTenant() {
        WorkspaceTestSupport.enter(1L);

        assertThatThrownBy(() -> sysTenantService.remove(List.of(10L))).isInstanceOf(BizException.class);

        verifyNoInteractions(sysTenantRepository);
    }

    @Test
    void disableRevokesSessionsAndTerminatesImpersonationAfterCommit() {
        WorkspaceTestSupport.enter(null);
        SysTenant tenant = new SysTenant();
        tenant.setId(10L);
        tenant.setStatus(1);
        tenant.setVersion(0);
        when(sysTenantRepository.findById(10L)).thenReturn(tenant);
        when(sysTenantRepository.updateStatus(10L, 0, tenant.getVersion())).thenReturn(1);

        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        sysTenantService.updateStatus(10L, 0, 0);

        // 停用还未提交时，两类会话都应保留
        verifyNoInteractions(sysLoginSessionService, sysImpersonationSessionService);

        TransactionSynchronizationUtils.triggerAfterCommit();

        verify(sysLoginSessionService).revokeActiveByTenantId(10L, LoginSessionRevokeReason.TENANT_DISABLED);
        verify(sysImpersonationSessionService).terminateAllByTargetTenant(10L);
    }

    @Test
    void archiveAlsoTerminatesImpersonation() {
        WorkspaceTestSupport.enter(null);
        SysTenant tenant = new SysTenant();
        tenant.setId(10L);
        tenant.setStatus(1);
        tenant.setVersion(0);
        when(sysTenantRepository.findById(10L)).thenReturn(tenant);
        when(sysTenantRepository.updateStatus(10L, 2, tenant.getVersion())).thenReturn(1);

        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        sysTenantService.updateStatus(10L, 2, 0);
        TransactionSynchronizationUtils.triggerAfterCommit();

        verify(sysImpersonationSessionService).terminateAllByTargetTenant(10L);
    }

    @Test
    void archiveRequiresNonNegativeVersion() {
        WorkspaceTestSupport.enter(null);

        assertThatThrownBy(() -> sysTenantService.updateStatus(10L, 2, null))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(ex.getMessageKey()).isEqualTo("common.version.required");
            });
        assertThatThrownBy(() -> sysTenantService.updateStatus(10L, 2, -1))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.BAD_REQUEST);
                assertThat(ex.getMessageKey()).isEqualTo("common.version.required");
            });

        verifyNoInteractions(sysTenantRepository);
    }
}
