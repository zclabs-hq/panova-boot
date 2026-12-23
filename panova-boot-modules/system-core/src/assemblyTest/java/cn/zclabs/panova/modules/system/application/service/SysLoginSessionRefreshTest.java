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
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import cn.zclabs.panova.modules.system.domain.model.LoginSessionRotationResult;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginSessionSetting;
import org.junit.jupiter.api.Test;

import java.time.Duration;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 刷新会话提前读取后仍用旧哈希和 ACTIVE 状态完成数据库条件更新
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysLoginSessionRefreshTest {

    @Test
    void reusesOneSessionReadAndOnePolicyReadForSuccessfulRotation() {
        Fixture fixture = new Fixture();
        when(fixture.repository.findActiveByRefreshTokenHash(TokenHasher.sha256Hex("old")))
            .thenReturn(fixture.session);
        when(fixture.repository.rotateOnRefresh(argThat(rotation -> rotation.sessionId() == 11L
                && TokenHasher.sha256Hex("old").equals(rotation.oldRefreshHash())
                && TokenHasher.sha256Hex("new-refresh").equals(rotation.newRefreshTokenHash())),
            eq(TokenHasher.sha256Hex("new-access")))).thenReturn(1);

        SysLoginSession read = fixture.service.getActiveByRefreshToken("old");
        Duration refreshTokenTtl = fixture.service.refreshTtl(LoginDevice.WEB, true);
        LoginSessionRotationResult result = fixture.service.rotateOnRefresh(
            read, "old", "new-access", "new-refresh", refreshTokenTtl);

        assertEquals(11L, result.sessionId());
        assertEquals(fixture.policy.retentionTtl(LoginDevice.WEB), refreshTokenTtl);
        verify(fixture.repository).findActiveByRefreshTokenHash(TokenHasher.sha256Hex("old"));
        verify(fixture.settings).getPlatformLoginSessionSetting();
        verify(fixture.revocations).logoutSessionByAccessTokenHash(7L, "old-access-hash");
    }

    @Test
    void casConflictRejectsWithoutLoggingOutOldAccessToken() {
        Fixture fixture = new Fixture();

        assertThrows(RuntimeException.class, () -> fixture.service.rotateOnRefresh(
            fixture.session, "old", "new-access", "new-refresh", Duration.ofDays(7)));

        verify(fixture.repository).rotateOnRefresh(argThat(rotation -> rotation.sessionId() == 11L
                && TokenHasher.sha256Hex("old").equals(rotation.oldRefreshHash())
                && TokenHasher.sha256Hex("new-refresh").equals(rotation.newRefreshTokenHash())),
            eq(TokenHasher.sha256Hex("new-access")));
        verify(fixture.revocations, never()).logoutSessionByAccessTokenHash(any(), any());
    }

    @Test
    void untrustedSessionWithDifferentOldHashIsRejectedBeforeUpdate() {
        Fixture fixture = new Fixture();
        fixture.session.setRefreshTokenHash(TokenHasher.sha256Hex("different"));

        assertThrows(RuntimeException.class, () -> fixture.service.rotateOnRefresh(
            fixture.session, "old", "new-access", "new-refresh", Duration.ofDays(7)));

        verifyNoMoreInteractions(fixture.repository);
    }

    private static final class Fixture {
        /** 登录会话仓储替身 */
        private final SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);
        /** 登录策略设置替身 */
        private final SysSettingValueService settings = mock(SysSettingValueService.class);
        /** 旧访问令牌撤销替身 */
        private final SessionRevocationManager revocations = mock(SessionRevocationManager.class);
        /** 本次测试使用的登录策略 */
        private final LoginSessionSetting policy = LoginSessionSetting.defaultSetting();
        /** 待轮换的活跃会话 */
        private final SysLoginSession session = SysLoginSession.builder()
            .userId(7L)
            .status(LoginSessionStatus.ACTIVE.getCode())
            .refreshTokenHash(TokenHasher.sha256Hex("old"))
            .accessTokenHash("old-access-hash")
            .loginDevice(LoginDevice.WEB.name())
            .build();
        /** 被测登录会话服务 */
        private final SysLoginSessionService service;

        private Fixture() {
            session.setId(11L);
            when(settings.getPlatformLoginSessionSetting()).thenReturn(policy);
            service = new SysLoginSessionService(repository, mock(SysUserRepository.class),
                mock(SysLoginSessionAssembler.class), mock(RefreshTokenManager.class),
                settings, mock(IpRegionLookup.class), revocations,
                mock(UserContextCache.class),
                mock(LoginLogRecorder.class),
                mock(org.springframework.context.ApplicationEventPublisher.class));
        }
    }
}
