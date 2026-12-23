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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.infrastructure.ipregion.IpRegionLookup;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.session.SessionRevocationManager;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.infrastructure.security.token.TokenHasher;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.api.enums.LoginSessionStatus;
import cn.zclabs.panova.modules.system.application.assembler.SysLoginSessionAssembler;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionRecordDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.model.RefreshTokenRotation;
import cn.zclabs.panova.modules.system.domain.repository.SysLoginSessionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.setting.LoginSessionSetting;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.modules.system.support.EmptyIpRegionLookupContext;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录会话按是否记住登录保存标记和过期时间，切换租户时沿用会话上的标记
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysLoginSessionRememberMeTest {

    /** 默认登录会话策略：浏览器端记住登录 7 天，未记住 1 天 */
    private final LoginSessionSetting policy = LoginSessionSetting.defaultSetting();

    /** 登录会话仓储替身 */
    private final SysLoginSessionRepository repository = mock(SysLoginSessionRepository.class);

    /** 设置读取替身 */
    private final SysSettingValueService settings = mock(SysSettingValueService.class);

    @Test
    void recordLoginStoresFlagAndExpiryForRememberedWebSession() {
        SysLoginSession saved = recordWebLogin(true);

        assertTrue(saved.isRemembered());
        assertExpiresAfter(saved.getExpiredAt(), policy.sessionTtl(LoginDevice.WEB, true));
    }

    @Test
    void recordLoginUsesShortSessionWhenNotRemembered() {
        SysLoginSession saved = recordWebLogin(false);

        assertFalse(saved.isRemembered());
        assertExpiresAfter(saved.getExpiredAt(), policy.sessionTtl(LoginDevice.WEB, false));
    }

    @Test
    void rememberMeOnlyAppliesToWebWhenPlatformAllows() {
        SysLoginSessionService service = service(mock(IpRegionLookup.class));
        when(settings.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting());

        assertTrue(service.shouldRememberLogin(LoginDevice.WEB, true));
        assertFalse(service.shouldRememberLogin(LoginDevice.WEB, false));
        assertFalse(service.shouldRememberLogin(LoginDevice.MOBILE_APP, true));
        assertFalse(service.shouldRememberLogin(LoginDevice.MINI_PROGRAM, true));

        when(settings.getPlatformLoginIdentitySetting()).thenReturn(new LoginIdentitySetting(false, false, false,
            OAuthLoginSetting.defaultSetting(), OAuthLoginSetting.defaultSetting(), OAuthLoginSetting.defaultSetting(), null, true));
        assertFalse(service.shouldRememberLogin(LoginDevice.WEB, true));
    }

    @Test
    void switchTenantKeepsRememberedSessionExpiry() {
        SysLoginSession session = SysLoginSession.builder()
            .id(11L)
            .userId(7L)
            .loginDevice(LoginDevice.WEB.name())
            .rememberMe(1)
            .refreshTokenHash("old-refresh-hash")
            .status(LoginSessionStatus.ACTIVE.getCode())
            .build();
        when(repository.findByAccessTokenHash(TokenHasher.sha256Hex("access"))).thenReturn(session);
        when(repository.rotateOnSwitchTenant(any(RefreshTokenRotation.class), eq(20L), eq(200L))).thenReturn(1);

        service(mock(IpRegionLookup.class)).rotateOnSwitchTenant("access", "new-refresh", 20L, 200L);

        ArgumentCaptor<RefreshTokenRotation> rotation = ArgumentCaptor.forClass(RefreshTokenRotation.class);
        verify(repository).rotateOnSwitchTenant(rotation.capture(), eq(20L), eq(200L));
        assertEquals(11L, rotation.getValue().sessionId());
        assertEquals("old-refresh-hash", rotation.getValue().oldRefreshHash());
        assertEquals(TokenHasher.sha256Hex("new-refresh"), rotation.getValue().newRefreshTokenHash());
        assertExpiresAfter(rotation.getValue().expiredAt(), policy.sessionTtl(LoginDevice.WEB, true));
        verify(settings, never()).getPlatformLoginIdentitySetting();
    }

    private SysLoginSession recordWebLogin(boolean rememberMe) {
        when(repository.findActiveByUserIdAndDevice(anyLong(), anyString())).thenReturn(List.of());
        try (EmptyIpRegionLookupContext ipContext = new EmptyIpRegionLookupContext();
             MockedStatic<IpUtils> ip = mockStatic(IpUtils.class)) {
            ip.when(IpUtils::getClientIp).thenReturn("8.8.8.8");
            service(ipContext.lookup()).recordLogin(new SysLoginSessionRecordDTO(
                7L, UserContext.Session.platform(), "access", "refresh", LoginDevice.WEB, rememberMe));
        }
        ArgumentCaptor<SysLoginSession> captor = ArgumentCaptor.forClass(SysLoginSession.class);
        verify(repository).save(captor.capture());
        return captor.getValue();
    }

    private SysLoginSessionService service(IpRegionLookup ipRegionLookup) {
        when(settings.getPlatformLoginSessionSetting()).thenReturn(policy);
        return new SysLoginSessionService(repository, mock(SysUserRepository.class),
            mock(SysLoginSessionAssembler.class), mock(RefreshTokenManager.class),
            settings, ipRegionLookup,
            mock(SessionRevocationManager.class), mock(UserContextCache.class), mock(LoginLogRecorder.class),
            mock(org.springframework.context.ApplicationEventPublisher.class));
    }

    private static void assertExpiresAfter(Instant expiredAt, Duration ttl) {
        Duration remaining = Duration.between(Instant.now(), expiredAt);
        assertTrue(remaining.compareTo(ttl) <= 0 && remaining.compareTo(ttl.minusMinutes(1)) > 0,
            "expiredAt=%s, ttl=%s".formatted(expiredAt, ttl));
    }
}
