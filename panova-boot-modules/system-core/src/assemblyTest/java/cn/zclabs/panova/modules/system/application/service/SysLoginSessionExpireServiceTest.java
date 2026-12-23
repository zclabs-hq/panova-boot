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

import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 到期任务只给真正更新成功的会话记事件，并且等事务提交后再投递
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysLoginSessionExpireServiceTest {

    @AfterEach
    void tearDown() {
        TransactionSynchronizationManager.clear();
    }

    @Test
    void expireSkipsEventsWhenUpdateMatchesZeroRows() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        LoginLogRecorder recorder = mock(LoginLogRecorder.class);
        SysLoginSession scanned = session(8L);
        when(repository.findActiveExpiredBefore(any(), anyInt())).thenReturn(List.of(scanned));
        when(repository.markExpired(any(), any())).thenReturn(List.of());

        SysLoginSessionService service = service(repository, recorder);
        assertEquals(0, service.expireStaleSessions());
        verify(recorder, never()).expired(any(), any());
    }

    @Test
    void expireRecordsOnlyAfterCommit() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        LoginLogRecorder recorder = mock(LoginLogRecorder.class);
        SysLoginSession expired = session(8L);
        when(repository.findActiveExpiredBefore(any(), anyInt())).thenReturn(List.of(expired));
        when(repository.markExpired(any(), any())).thenReturn(List.of(expired));

        TransactionSynchronizationManager.setActualTransactionActive(true);
        TransactionSynchronizationManager.initSynchronization();
        SysLoginSessionService service = service(repository, recorder);
        assertEquals(1, service.expireStaleSessions());
        verify(recorder, never()).expired(any(), any());

        TransactionSynchronizationManager.getSynchronizations()
            .forEach(org.springframework.transaction.support.TransactionSynchronization::afterCommit);
        verify(recorder).expired(any(), any());
    }

    private static SysLoginSessionService service(SysLoginSessionRepository repository, LoginLogRecorder recorder) {
        return new SysLoginSessionService(
            repository,
            mock(SysUserRepository.class),
            mock(SysLoginSessionAssembler.class),
            mock(RefreshTokenManager.class),
            mock(SysSettingValueService.class),
            mock(IpRegionLookup.class),
            mock(SessionRevocationManager.class),
            mock(UserContextCache.class),
            recorder,
            mock(org.springframework.context.ApplicationEventPublisher.class));
    }

    private static SysLoginSession session(Long id) {
        return SysLoginSession.builder()
            .id(id)
            .userId(42L)
            .tenantId(9L)
            .loginDevice("WEB")
            .expiredAt(Instant.parse("2026-09-01T00:00:00Z"))
            .build();
    }
}
