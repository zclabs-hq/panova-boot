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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionRevokeReason;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionRecordDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthTokenVO.PreviousLogin;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginSessionSetting;
import cn.zclabs.panova.modules.system.support.EmptyIpRegionLookupContext;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.transaction.support.TransactionSynchronizationUtils;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证登录会话保存本次 IP，并返回上次登录的时间、IP 和归属地
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysLoginSessionServiceTest {

    @ParameterizedTest
    @CsvSource({
        ",",
        "1.1.1.1, Australia|Queensland|Brisbane",
        "8.8.4.4, ''",
        "127.0.0.1, Reserved|Reserved|Reserved"
    })
    void recordLoginKeepsCurrentIpAndReturnsThePreviousLogin(String previousIp, String previousRegion) {
        verifyRecordedLogin(previousIp, previousRegion, Chars.EMPTY);
    }

    @Test
    void recordLoginPreservesLongRegion() {
        String region = "Argentina|Buenos Aires|Ciudad del Libertador General San Martín|"
            + "INSTITUTO NACIONAL DE TECNOLOGIA INDUSTRIAL CENTROS DE INVESTIGACION";
        verifyRecordedLogin(null, null, region);
    }

    private void verifyRecordedLogin(String previousIp, String previousRegion, String currentRegion) {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        SysUserRepository users = mock(SysUserRepository.class);
        SysSettingValueService settingValueService = mock(SysSettingValueService.class);
        when(settingValueService.getPlatformLoginSessionSetting()).thenReturn(LoginSessionSetting.defaultSetting());
        when(repository.findActiveByUserIdAndDevice(7L, LoginDevice.WEB.name())).thenReturn(List.of());
        Instant previousTime = Instant.parse("2026-11-18T10:42:00Z");
        SysUser user = new SysUser();
        user.setAccount("test-user");
        if (previousIp != null) {
            user.setLastLoginTime(previousTime);
            user.setLastLoginIp(previousIp);
        }
        when(users.findById(7L)).thenReturn(user);

        IpRegionLookup ipRegionLookup = mock(IpRegionLookup.class);
        when(ipRegionLookup.searchFormatted("8.8.8.8")).thenReturn(currentRegion);
        when(ipRegionLookup.searchFormatted("1.1.1.1")).thenReturn("Australia|Queensland|Brisbane");
        when(ipRegionLookup.searchFormatted("8.8.4.4")).thenReturn(Chars.EMPTY);
        when(ipRegionLookup.searchFormatted("127.0.0.1")).thenReturn("Reserved|Reserved|Reserved");

        LoginLogRecorder loginLogRecorder = mock(LoginLogRecorder.class);
        try (MockedStatic<IpUtils> ip = org.mockito.Mockito.mockStatic(IpUtils.class)) {
            ip.when(IpUtils::getClientIp).thenReturn("8.8.8.8");
            ip.when(IpUtils::getUserAgent).thenReturn("Mozilla/5.0");
            ip.when(() -> IpUtils.truncateUserAgent("Mozilla/5.0")).thenReturn("Mozilla/5.0");

            SysLoginSessionService service = new SysLoginSessionService(
                repository,
                users,
                new SysLoginSessionAssemblerImpl(),
                mock(RefreshTokenManager.class),
                settingValueService,
                ipRegionLookup,
                mock(SessionRevocationManager.class),
                mock(UserContextCache.class),
                loginLogRecorder,
                mock(ApplicationEventPublisher.class));
            UserContext.Session sessionContext = UserContext.Session.tenant(10L, 20L, 30L, 40L, 50L);
            TransactionSynchronizationManager.initSynchronization();
            TransactionSynchronizationManager.setActualTransactionActive(true);
            PreviousLogin recorded = service.recordLogin(new SysLoginSessionRecordDTO(
                7L, sessionContext, "access-token", "refresh-token", LoginDevice.WEB, false));
            assertEquals(previousIp == null ? null : new PreviousLogin(previousTime, previousIp, previousRegion),
                recorded);

            ArgumentCaptor<SysLoginSession> captor = ArgumentCaptor.forClass(SysLoginSession.class);
            var order = inOrder(users, repository);
            order.verify(users).findById(7L);
            order.verify(repository).save(captor.capture());
            order.verify(users).updateLoginInfo(eq(7L), eq("8.8.8.8"), any(Instant.class));
            SysLoginSession saved = captor.getValue();
            assertEquals(7L, saved.getUserId());
            assertEquals(10L, saved.getTenantId());
            assertEquals(20L, saved.getTenantUserId());
            assertEquals(sessionContext.contextType().getCode(), saved.getContextType());
            assertEquals(LoginDevice.WEB.name(), saved.getLoginDevice());
            assertEquals("8.8.8.8", saved.getClientIp());
            assertEquals(currentRegion, saved.getClientRegion());
            assertEquals("Mozilla/5.0", saved.getUserAgent());
            assertEquals(LoginSessionStatus.ACTIVE.getCode(), saved.getStatus());
            assertNotNull(saved.getAccessTokenHash());
            assertNotNull(saved.getRefreshTokenHash());
            verify(repository).findActiveByUserIdAndDevice(7L, LoginDevice.WEB.name());
            verify(loginLogRecorder, never()).loginSucceeded(any(), any());
            TransactionSynchronizationUtils.triggerAfterCommit();
            verify(loginLogRecorder).loginSucceeded(
                new LoginLogRecorder.Session(saved.getId(), 7L, "test-user", 10L, "WEB"), saved.getExpiredAt());
        } finally {
            TransactionSynchronizationManager.clear();
        }
    }

    /**
     * 新会话写入后，再为被替换的同类设备会话记录撤销日志，并附上新会话 ID
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Test
    void recordLoginWritesReplacementTargetAfterNewSessionSaved() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        SysSettingValueService settingValueService = mock(SysSettingValueService.class);
        LoginLogRecorder loginLogRecorder = mock(LoginLogRecorder.class);
        SessionRevocationManager sessionRevocationManager = mock(SessionRevocationManager.class);
        when(settingValueService.getPlatformLoginSessionSetting())
            .thenReturn(new LoginSessionSetting(1, 10080, 1440, 1, 43200, 1, 43200, 1, 10080));
        SysLoginSession previous = SysLoginSession.builder()
            .id(111L)
            .userId(7L)
            .tenantId(10L)
            .loginDevice(LoginDevice.WEB.name())
            .accessTokenHash("old-hash")
            .clientIp("1.2.3.4")
            .createdAt(LocalDateTime.of(2026, 9, 1, 8, 0).toInstant(java.time.ZoneOffset.UTC))
            .build();
        when(repository.findActiveByUserIdAndDevice(7L, LoginDevice.WEB.name())).thenReturn(List.of(previous));
        doAnswer(invocation -> {
            SysLoginSession saved = invocation.getArgument(0);
            saved.setId(888L);
            return null;
        }).when(repository).save(any());

        try (EmptyIpRegionLookupContext ipContext = new EmptyIpRegionLookupContext();
             MockedStatic<IpUtils> ip = org.mockito.Mockito.mockStatic(IpUtils.class)) {
            ip.when(IpUtils::getClientIp).thenReturn("8.8.8.8");
            ip.when(IpUtils::getUserAgent).thenReturn("Mozilla/5.0");
            ip.when(() -> IpUtils.truncateUserAgent("Mozilla/5.0")).thenReturn("Mozilla/5.0");

            SysLoginSessionService service = new SysLoginSessionService(
                repository,
                mock(SysUserRepository.class),
                new SysLoginSessionAssemblerImpl(),
                mock(RefreshTokenManager.class),
                settingValueService,
                ipContext.lookup(),
                sessionRevocationManager,
                mock(UserContextCache.class),
                loginLogRecorder,
                mock(org.springframework.context.ApplicationEventPublisher.class));
            service.recordLogin(new SysLoginSessionRecordDTO(
                7L, UserContext.Session.tenant(10L, 20L, 30L, 40L, 50L), "access-token", "refresh-token", LoginDevice.WEB, false));
        }

        ArgumentCaptor<Map<String, Object>> contextCaptor = ArgumentCaptor.captor();
        verify(repository).revokeActiveByIds(List.of(111L), LoginSessionRevokeReason.REPLACED);
        verify(sessionRevocationManager).replaceSessionByAccessTokenHash(7L, "old-hash");
        verify(loginLogRecorder).replaced(
            eq(new LoginLogRecorder.Session(111L, 7L, null, 10L, LoginDevice.WEB.name())), eq("REPLACED"), eq(7L),
            contextCaptor.capture());
        assertEquals("888", contextCaptor.getValue().get("replaced_by_session_id"));
        assertEquals("1.2.3.4", contextCaptor.getValue().get("replaced_session_client_ip"));
        assertEquals(
            Instant.parse("2026-09-01T08:00:00Z").toString(),
            contextCaptor.getValue().get("replaced_session_created_at"));
    }

    /**
     * 改密时在事务内标记该用户的活跃会话为已吊销，提交后再注销登录并作废全部刷新令牌
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Test
    void revokeAllByUserRevokesSessionsAndDropsRefreshTokens() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        RefreshTokenManager refreshTokenManager = mock(RefreshTokenManager.class);
        SessionRevocationManager sessionRevocationManager = mock(SessionRevocationManager.class);
        LoginLogRecorder loginLogRecorder = mock(LoginLogRecorder.class);
        SysLoginSession session = SysLoginSession.builder().id(11L).userId(7L).accessTokenHash("a-hash").build();
        when(repository.findActiveByUserId(7L)).thenReturn(List.of(session));
        when(repository.revokeAllActiveByUserId(7L, LoginSessionRevokeReason.PASSWORD_CHANGED)).thenReturn(1);

        SysLoginSessionService service = new SysLoginSessionService(
            repository,
            mock(SysUserRepository.class),
            new SysLoginSessionAssemblerImpl(),
            refreshTokenManager,
            mock(SysSettingValueService.class),
            mock(IpRegionLookup.class),
            sessionRevocationManager,
            mock(UserContextCache.class),
            loginLogRecorder,
            mock(org.springframework.context.ApplicationEventPublisher.class));

        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            service.revokeAllByUser(7L, LoginSessionRevokeReason.PASSWORD_CHANGED);

            verify(sessionRevocationManager, never()).revokeUserSessions(7L);
            verify(refreshTokenManager, never()).revokeAllByUserId(7L);

            TransactionSynchronizationUtils.triggerAfterCommit();
        } finally {
            TransactionSynchronizationManager.clear();
        }

        verify(repository).revokeAllActiveByUserId(7L, LoginSessionRevokeReason.PASSWORD_CHANGED);
        verify(sessionRevocationManager).revokeUserSessions(7L);
        verify(refreshTokenManager).revokeAllByUserId(7L);
    }

    @Test
    void revokeOthersBySelfRevokesOnlyOtherActiveSessionsAndKeepsCurrent() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        SessionRevocationManager sessionRevocationManager = mock(SessionRevocationManager.class);
        LoginLogRecorder loginLogRecorder = mock(LoginLogRecorder.class);

        String currentToken = "current-access-token";
        SysLoginSession currentSession = SysLoginSession.builder()
            .id(100L)
            .userId(7L)
            .accessTokenHash(TokenHasher.sha256Hex(currentToken))
            .status(LoginSessionStatus.ACTIVE.getCode())
            .build();
        SysLoginSession other1 = SysLoginSession.builder()
            .id(101L)
            .userId(7L)
            .tenantId(10L)
            .loginDevice(LoginDevice.WEB.name())
            .accessTokenHash("other-hash-1")
            .status(LoginSessionStatus.ACTIVE.getCode())
            .build();
        SysLoginSession other2 = SysLoginSession.builder()
            .id(102L)
            .userId(7L)
            .loginDevice(LoginDevice.MOBILE_APP.name())
            .accessTokenHash("other-hash-2")
            .status(LoginSessionStatus.ACTIVE.getCode())
            .build();

        when(repository.findByAccessTokenHash(TokenHasher.sha256Hex(currentToken))).thenReturn(currentSession);
        when(repository.findActiveByUserIdExcluding(7L, 100L)).thenReturn(List.of(other1, other2));
        when(repository.revokeActiveByIds(List.of(101L, 102L), LoginSessionRevokeReason.KICKED)).thenReturn(2);

        SysLoginSessionService service = new SysLoginSessionService(
            repository,
            mock(SysUserRepository.class),
            new SysLoginSessionAssemblerImpl(),
            mock(RefreshTokenManager.class),
            mock(SysSettingValueService.class),
            mock(IpRegionLookup.class),
            sessionRevocationManager,
            mock(UserContextCache.class),
            loginLogRecorder,
            mock(ApplicationEventPublisher.class));

        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        int revoked;
        try {
            revoked = service.revokeOthersBySelf(7L, currentToken);

            verify(sessionRevocationManager, never()).revokeSessionByAccessTokenHash(any(), any());
            verify(sessionRevocationManager, never()).revokeUserSessions(any(Long.class));

            TransactionSynchronizationUtils.triggerAfterCommit();
        } finally {
            TransactionSynchronizationManager.clear();
        }

        assertEquals(2, revoked);
        verify(repository).revokeActiveByIds(List.of(101L, 102L), LoginSessionRevokeReason.KICKED);
        verify(sessionRevocationManager).revokeSessionByAccessTokenHash(7L, "other-hash-1");
        verify(sessionRevocationManager).revokeSessionByAccessTokenHash(7L, "other-hash-2");
        verify(sessionRevocationManager, never()).revokeSessionByAccessTokenHash(7L, currentSession.getAccessTokenHash());
        verify(sessionRevocationManager, never()).revokeUserSessions(any(Long.class));
        verify(loginLogRecorder).revoked(
            new LoginLogRecorder.Session(101L, 7L, null, 10L, LoginDevice.WEB.name()),
            LoginSessionRevokeReason.KICKED.name());
        verify(loginLogRecorder).revoked(
            new LoginLogRecorder.Session(102L, 7L, null, null, LoginDevice.MOBILE_APP.name()),
            LoginSessionRevokeReason.KICKED.name());
    }

    @Test
    void revokeOthersBySelfReturnsZeroWhenNoOtherActiveSessions() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        SessionRevocationManager sessionRevocationManager = mock(SessionRevocationManager.class);
        String currentToken = "current-access-token";
        SysLoginSession currentSession = SysLoginSession.builder()
            .id(100L)
            .userId(7L)
            .accessTokenHash(TokenHasher.sha256Hex(currentToken))
            .status(LoginSessionStatus.ACTIVE.getCode())
            .build();
        when(repository.findByAccessTokenHash(TokenHasher.sha256Hex(currentToken))).thenReturn(currentSession);
        when(repository.findActiveByUserIdExcluding(7L, 100L)).thenReturn(List.of());

        SysLoginSessionService service = new SysLoginSessionService(
            repository,
            mock(SysUserRepository.class),
            new SysLoginSessionAssemblerImpl(),
            mock(RefreshTokenManager.class),
            mock(SysSettingValueService.class),
            mock(IpRegionLookup.class),
            sessionRevocationManager,
            mock(UserContextCache.class),
            mock(LoginLogRecorder.class),
            mock(ApplicationEventPublisher.class));

        int revoked = service.revokeOthersBySelf(7L, currentToken);

        assertEquals(0, revoked);
        verify(repository, never()).revokeActiveByIds(any(), any());
        verify(sessionRevocationManager, never()).revokeSessionByAccessTokenHash(any(), any());
    }

    @Test
    void revokeOthersBySelfThrowsWhenCurrentSessionMissingOrNotOwned() {
        SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        SessionRevocationManager sessionRevocationManager = mock(SessionRevocationManager.class);
        SysLoginSessionService service = new SysLoginSessionService(
            repository,
            mock(SysUserRepository.class),
            new SysLoginSessionAssemblerImpl(),
            mock(RefreshTokenManager.class),
            mock(SysSettingValueService.class),
            mock(IpRegionLookup.class),
            sessionRevocationManager,
            mock(UserContextCache.class),
            mock(LoginLogRecorder.class),
            mock(ApplicationEventPublisher.class));

        BizException missing = assertThrows(BizException.class,
            () -> service.revokeOthersBySelf(7L, "impersonation-or-missing-token"));
        assertEquals("system.login-session.current-not-found", missing.getMessageKey());

        String otherOwnerToken = "other-user-token";
        when(repository.findByAccessTokenHash(TokenHasher.sha256Hex(otherOwnerToken))).thenReturn(
            SysLoginSession.builder()
                .id(200L)
                .userId(99L)
                .status(LoginSessionStatus.ACTIVE.getCode())
                .build());
        BizException wrongOwner = assertThrows(BizException.class,
            () -> service.revokeOthersBySelf(7L, otherOwnerToken));
        assertEquals("system.login-session.current-not-found", wrongOwner.getMessageKey());
        verify(repository, never()).findActiveByUserIdExcluding(any(), any());
        verify(sessionRevocationManager, never()).revokeSessionByAccessTokenHash(any(), any());
    }
}
