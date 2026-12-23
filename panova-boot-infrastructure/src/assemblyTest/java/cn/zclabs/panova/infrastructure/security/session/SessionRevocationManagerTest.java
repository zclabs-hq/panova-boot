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

package cn.zclabs.panova.infrastructure.security.session;

import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.dev33.satoken.dao.SaTokenDao;
import cn.dev33.satoken.session.SaSession;
import cn.dev33.satoken.session.SaTerminalInfo;
import cn.dev33.satoken.stp.StpUtil;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.MockedStatic;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

/**
 * 按 access token 哈希只命中首个匹配令牌，三动作各自独立
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
@ExtendWith(MockitoExtension.class)
class SessionRevocationManagerTest {

    @Mock
    private UserContextCache userContextCache;

    @Mock
    private SessionContextCache sessionContextCache;

    @Test
    void revokeHitsFirstMatchingTokenOnly() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        String first = "token-first";
        String second = "token-second-same-hash-target-never";
        String hash = TokenHasher.sha256Hex(first);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getTokenValueListByLoginId(7L)).thenReturn(List.of(first, second, first));
            manager.revokeSessionByAccessTokenHash(7L, hash);
            stp.verify(() -> StpUtil.kickoutByTokenValue(first));
            stp.verify(() -> StpUtil.kickoutByTokenValue(second), never());
            stp.verify(() -> StpUtil.replacedByTokenValue(first), never());
            stp.verify(() -> StpUtil.logoutByTokenValue(first), never());
        }
        verify(sessionContextCache).evict(first);
        verify(sessionContextCache, never()).evict(second);
    }

    @Test
    void replaceHitsFirstMatchingTokenOnly() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        String first = "replace-first";
        String second = "replace-second";
        String hash = TokenHasher.sha256Hex(first);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getTokenValueListByLoginId(9L)).thenReturn(List.of(first, second));
            manager.replaceSessionByAccessTokenHash(9L, hash);
            stp.verify(() -> StpUtil.replacedByTokenValue(first));
            stp.verify(() -> StpUtil.replacedByTokenValue(second), never());
            stp.verify(() -> StpUtil.kickoutByTokenValue(first), never());
            stp.verify(() -> StpUtil.logoutByTokenValue(first), never());
        }
        verify(sessionContextCache).evict(first);
        verify(sessionContextCache, never()).evict(second);
    }

    @Test
    void logoutHitsFirstMatchingTokenOnly() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        String first = "logout-first";
        String second = "logout-second";
        String hash = TokenHasher.sha256Hex(first);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getTokenValueListByLoginId(11L)).thenReturn(List.of(first, second));
            manager.logoutSessionByAccessTokenHash(11L, hash);
            stp.verify(() -> StpUtil.logoutByTokenValue(first));
            stp.verify(() -> StpUtil.logoutByTokenValue(second), never());
            stp.verify(() -> StpUtil.kickoutByTokenValue(first), never());
            stp.verify(() -> StpUtil.replacedByTokenValue(first), never());
        }
        verify(sessionContextCache).evict(first);
        verify(sessionContextCache, never()).evict(second);
    }

    @Test
    void unmatchedHashPerformsNoAction() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getTokenValueListByLoginId(13L)).thenReturn(List.of("a", "b"));
            manager.revokeSessionByAccessTokenHash(13L, TokenHasher.sha256Hex("missing"));
            manager.replaceSessionByAccessTokenHash(13L, TokenHasher.sha256Hex("missing"));
            manager.logoutSessionByAccessTokenHash(13L, TokenHasher.sha256Hex("missing"));
            stp.verify(() -> StpUtil.kickoutByTokenValue(org.mockito.ArgumentMatchers.anyString()), never());
            stp.verify(() -> StpUtil.replacedByTokenValue(org.mockito.ArgumentMatchers.anyString()), never());
            stp.verify(() -> StpUtil.logoutByTokenValue(org.mockito.ArgumentMatchers.anyString()), never());
        }
        verifyNoInteractions(sessionContextCache);
    }

    @Test
    void blankHashPerformsNoLookup() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            manager.revokeSessionByAccessTokenHash(15L, " ");
            manager.replaceSessionByAccessTokenHash(null, TokenHasher.sha256Hex("x"));
            manager.logoutSessionByAccessTokenHash(15L, null);
            stp.verifyNoInteractions();
        }
        verifyNoInteractions(sessionContextCache);
    }
    @Test
    void expiredTokenRemovesTerminalInsteadOfLogout() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        String expired = "expired-token";
        SaSession session = sessionWithTerminals(expired, "alive-token");
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getTokenValueListByLoginId(17L)).thenReturn(List.of(expired, "alive-token"));
            stp.when(() -> StpUtil.getTokenTimeout(expired)).thenReturn(SaTokenDao.NOT_VALUE_EXPIRE);
            stp.when(() -> StpUtil.getSessionByLoginId(17L, false)).thenReturn(session);

            manager.logoutSessionByAccessTokenHash(17L, TokenHasher.sha256Hex(expired));

            stp.verify(() -> StpUtil.logoutByTokenValue(expired), never());
        }
        assertEquals(List.of("alive-token"), tokenValues(session));
        verify(session).update();
        verify(sessionContextCache).evict(expired);
    }

    @Test
    void pruneRemovesOnlyGoneTerminals() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        SaSession session = sessionWithTerminals("gone-1", "alive", "gone-2");
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getSessionByLoginId(19L, false)).thenReturn(session);
            stp.when(() -> StpUtil.getTokenTimeout("gone-1")).thenReturn(SaTokenDao.NOT_VALUE_EXPIRE);
            stp.when(() -> StpUtil.getTokenTimeout("gone-2")).thenReturn(SaTokenDao.NOT_VALUE_EXPIRE);
            stp.when(() -> StpUtil.getTokenTimeout("alive")).thenReturn(600L);

            manager.pruneExpiredTerminals(List.of(19L, 19L));
        }
        assertEquals(List.of("alive"), tokenValues(session));
        verify(session).update();
    }

    @Test
    void pruneSkipsWriteWhenAllTerminalsAlive() {
        SessionRevocationManager manager
            = new SessionRevocationManager(sessionContextCache, userContextCache);
        SaSession session = sessionWithTerminals("alive");
        try (MockedStatic<StpUtil> stp = mockStatic(StpUtil.class)) {
            stp.when(() -> StpUtil.getSessionByLoginId(21L, false)).thenReturn(session);
            stp.when(() -> StpUtil.getTokenTimeout("alive")).thenReturn(600L);

            manager.pruneExpiredTerminals(List.of(21L));
        }
        assertEquals(List.of("alive"), tokenValues(session));
        verify(session, never()).update();
    }

    private static SaSession sessionWithTerminals(String... tokenValues) {
        List<SaTerminalInfo> terminals = new ArrayList<>();
        for (String tokenValue : tokenValues) {
            terminals.add(new SaTerminalInfo().setTokenValue(tokenValue));
        }
        SaSession session = mock(SaSession.class);
        when(session.getTerminalList()).thenReturn(terminals);
        org.mockito.Mockito.lenient().when(session.terminalListCopy()).thenAnswer(_ -> new ArrayList<>(terminals));
        return session;
    }

    private static List<String> tokenValues(SaSession session) {
        return session.getTerminalList().stream().map(SaTerminalInfo::getTokenValue).toList();
    }
}
