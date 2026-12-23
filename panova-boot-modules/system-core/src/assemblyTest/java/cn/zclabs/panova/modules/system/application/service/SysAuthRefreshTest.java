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

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaManager;
import cn.zclabs.panova.infrastructure.security.captcha.PowChallengeManager;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.CaptchaPassTokenManager;
import cn.zclabs.panova.infrastructure.security.token.OAuthBindTokenManager;
import cn.zclabs.panova.infrastructure.security.token.PreAuthTokenManager;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthCaptchaAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthRefreshDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthTokenVO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.model.LoginSessionRotationResult;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 刷新令牌时复用完整缓存，缺失时重建，并在失败时只清理新令牌
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-22
 */
class SysAuthRefreshTest {

    /** 登录用户 ID */
    private static final Long USER_ID = 7L;
    /** 租户 ID */
    private static final Long TENANT_ID = 20L;
    /** 待读取并作废的旧刷新令牌 */
    private static final String OLD_REFRESH = "old-refresh";
    /** 本次签发的新刷新令牌 */
    private static final String NEW_REFRESH = "new-refresh";
    /** 本次签发的新访问令牌 */
    private static final String NEW_ACCESS = "new-access";
    /** 当前登录端保持时长 */
    private static final Duration DEVICE_TTL = Duration.ofDays(7);

    @AfterEach
    void clearContext() {
        UserContextHolder.clear();
    }

    @Test
    void platformAndTenantRefreshDelegateCacheDecisionWithoutRebuildingInService() {
        for (Long tenantId : new Long[]{null, TENANT_ID}) {
            Fixture fixture = new Fixture(tenantId);
            when(fixture.userCache.refreshOrRebuild(eq(USER_ID), eq(tenantId), any(), any()))
                .thenReturn(context(USER_ID, "ROLE"));

            SysAuthTokenVO response = fixture.refresh();

            assertEquals(NEW_ACCESS, response.getAccessToken());
            assertEquals(NEW_REFRESH, response.getRefreshToken());
            verify(fixture.userCache).refreshOrRebuild(eq(USER_ID), eq(tenantId), any(), any());
            verify(fixture.roles, never()).findEnabledByUserId(USER_ID);
            verify(fixture.menus, never()).listGrantedPermissions(any(), any(), any());
            verify(fixture.userCache, never()).savePermissions(eq(USER_ID), eq(tenantId), any());
            verify(fixture.sessions)
                .rotateOnRefresh(fixture.loginSession, OLD_REFRESH, NEW_ACCESS, NEW_REFRESH, DEVICE_TTL);
        }
    }

    @Test
    void refreshPassesNewRoleAndPermissionLoadersToCache() {
        Fixture fixture = new Fixture(null);
        fixture.prepareRebuild();

        fixture.refresh();

        verify(fixture.menus).listGrantedPermissions(USER_ID, List.of("fresh-role"), null);
        verify(fixture.userCache).refreshOrRebuild(eq(USER_ID), isNull(), any(), any());
    }

    @Test
    void revokedOrMismatchedSessionAndDisabledUserRejectBeforeIssuing() {
        Fixture revoked = new Fixture(null);
        when(revoked.sessions.getActiveByRefreshToken(OLD_REFRESH)).thenReturn(null);
        assertThrows(RuntimeException.class, revoked::refresh);
        verify(revoked.refreshTokens, never()).revoke(OLD_REFRESH);

        Fixture mismatch = new Fixture(null);
        when(mismatch.loginSession.getUserId()).thenReturn(99L);
        assertThrows(RuntimeException.class, mismatch::refresh);
        verify(mismatch.refreshTokens, never()).revoke(OLD_REFRESH);

        Fixture wrongTenant = new Fixture(TENANT_ID);
        when(wrongTenant.loginSession.getTenantId()).thenReturn(21L);
        assertThrows(RuntimeException.class, wrongTenant::refresh);
        verify(wrongTenant.refreshTokens, never()).revoke(OLD_REFRESH);

        Fixture wrongDevice = new Fixture(null);
        when(wrongDevice.loginSession.getLoginDevice()).thenReturn(LoginDevice.PDA_APP.name());
        assertThrows(RuntimeException.class, wrongDevice::refresh);
        verify(wrongDevice.refreshTokens, never()).revoke(OLD_REFRESH);

        Fixture disabled = new Fixture(null);
        disabled.user.setStatus(CommonStatus.DISABLED.getCode());
        assertThrows(RuntimeException.class, disabled::refresh);
        verify(disabled.refreshTokens, never()).revoke(OLD_REFRESH);
    }

    @Test
    void losingLastPlatformRoleBlocksRefreshAndSessionRecovery() {
        Fixture fixture = new Fixture(null);
        when(fixture.roles.existsEnabledPlatformRoleByUserId(USER_ID)).thenReturn(false);
        when(fixture.sessions.getActiveByAccessToken(NEW_ACCESS)).thenReturn(fixture.loginSession);
        when(fixture.loginSession.isPlatform()).thenReturn(true);

        assertEquals(ResultCode.REFRESH_TOKEN_INVALID.getCode(), assertThrows(BizException.class, fixture::refresh).getCode());
        assertEquals(ResultCode.ACCESS_TOKEN_INVALID.getCode(), assertThrows(BizException.class,
            () -> fixture.service.loadSession(USER_ID, NEW_ACCESS)).getCode());
        assertEquals(ResultCode.ACCESS_TOKEN_INVALID.getCode(), assertThrows(BizException.class,
            () -> fixture.service.loadUserContext(USER_ID, null)).getCode());
        verify(fixture.userCache, never()).refreshOrRebuild(eq(USER_ID), isNull(), any(), any());
    }

    @Test
    void tenantMemberDisabledRejectsBeforeIssuing() {
        Fixture fixture = new Fixture(TENANT_ID);
        fixture.membership.setStatus(CommonStatus.DISABLED.getCode());

        assertThrows(RuntimeException.class, fixture::refresh);

        verify(fixture.refreshTokens, never()).revoke(OLD_REFRESH);
        verify(fixture.userCache, never()).refreshOrRebuild(eq(USER_ID), eq(TENANT_ID), any(), any());
    }

    @Test
    void rememberedSessionRefreshKeepsRememberedDuration() {
        Fixture fixture = new Fixture(null);
        when(fixture.loginSession.isRemembered()).thenReturn(true);
        when(fixture.userCache.refreshOrRebuild(eq(USER_ID), isNull(), any(), any()))
            .thenReturn(context(USER_ID, "ROLE"));

        fixture.refresh();

        verify(fixture.sessions).refreshTtl(LoginDevice.WEB, true);
    }

    @Test
    void rotationConflictKeepsSharedUserCacheAndCleansNewTokensIndependently() {
        Fixture fixture = new Fixture(null);
        when(fixture.userCache.refreshOrRebuild(eq(USER_ID), isNull(), any(), any()))
            .thenReturn(context(USER_ID, "ROLE"));
        when(fixture.sessions.rotateOnRefresh(fixture.loginSession, OLD_REFRESH, NEW_ACCESS, NEW_REFRESH, DEVICE_TTL))
            .thenThrow(new IllegalStateException("CAS conflict"));
        fixture.logoutFails = true;
        doThrow(new IllegalStateException("session cleanup failed")).when(fixture.sessionCache).evict(NEW_ACCESS);
        doThrow(new IllegalStateException("refresh cleanup failed")).when(fixture.refreshTokens).revoke(NEW_REFRESH);

        IllegalStateException failure = assertThrows(IllegalStateException.class, fixture::refresh);

        assertEquals("CAS conflict", failure.getMessage());
        verify(fixture.sessionCache).evict(NEW_ACCESS);
        verify(fixture.refreshTokens).revoke(NEW_REFRESH);
        verify(fixture.userCache, never()).evict(USER_ID, null);
    }

    @Test
    void signingFailureCleansNewAccessStateButNeverEvictsSharedUserCache() {
        Fixture fixture = new Fixture(null);
        when(fixture.userCache.refreshOrRebuild(eq(USER_ID), isNull(), any(), any()))
            .thenReturn(context(USER_ID, "ROLE"));
        when(fixture.refreshTokens.issue(USER_ID, null, LoginDevice.WEB.name(), DEVICE_TTL))
            .thenThrow(new IllegalStateException("issue failed"));
        doThrow(new IllegalStateException("session cleanup failed")).when(fixture.sessionCache).evict(NEW_ACCESS);

        IllegalStateException failure = assertThrows(IllegalStateException.class, fixture::refresh);

        assertEquals("issue failed", failure.getMessage());
        verify(fixture.sessionCache).evict(NEW_ACCESS);
        verify(fixture.userCache, never()).evict(USER_ID, null);
        verify(fixture.refreshTokens, never()).revoke(NEW_REFRESH);
    }

    private static UserContext context(Long userId, String role) {
        return new UserContext(userId, "user", "用户", null, null, List.of(), List.of(role), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }

    private static final class Fixture {
        /** 用户仓储替身 */
        private final SysUserRepository users = mock(SysUserRepository.class);
        /** 角色仓储替身 */
        private final SysRoleRepository roles = mock(SysRoleRepository.class);
        /** 菜单权限查询替身 */
        private final SysMenuService menus = mock(SysMenuService.class);
        /** 租户成员仓储替身 */
        private final SysTenantUserRepository members = mock(SysTenantUserRepository.class);
        /** 登录会话服务替身 */
        private final SysLoginSessionService sessions = mock(SysLoginSessionService.class);
        /** 刷新令牌管理替身 */
        private final RefreshTokenManager refreshTokens = mock(RefreshTokenManager.class);
        /** 用户共享缓存替身 */
        private final UserContextCache userCache = mock(UserContextCache.class);
        /** 访问令牌会话缓存替身 */
        private final SessionContextCache sessionCache = mock(SessionContextCache.class);
        /** 实时读取的用户 */
        private final SysUser user = new SysUser();
        /** 实时读取的成员关系 */
        private final SysTenantUser membership = SysTenantUser.builder().build();
        /** 旧刷新令牌对应的会话 */
        private final SysLoginSession loginSession = mock(SysLoginSession.class);
        /** 被测认证服务 */
        private final SysAuthService service;
        /** 是否让访问令牌撤销抛错 */
        private boolean logoutFails;

        private Fixture(Long tenantId) {
            user.setId(USER_ID);
            user.setStatus(CommonStatus.ENABLED.getCode());
            user.setAccount("user");
            when(users.findById(USER_ID)).thenReturn(user);
            when(roles.existsEnabledPlatformRoleByUserId(USER_ID)).thenReturn(tenantId == null);
            when(refreshTokens.validate(OLD_REFRESH))
                .thenReturn(Optional.of(
                    new RefreshTokenManager.RefreshRecord(USER_ID, tenantId, LoginDevice.WEB.name())));
            when(sessions.getActiveByRefreshToken(OLD_REFRESH)).thenReturn(loginSession);
            when(loginSession.isActive()).thenReturn(true);
            when(loginSession.getUserId()).thenReturn(USER_ID);
            when(loginSession.getTenantId()).thenReturn(tenantId);
            when(loginSession.getLoginDevice()).thenReturn(LoginDevice.WEB.name());
            when(sessions.refreshTtl(any(), anyBoolean())).thenReturn(DEVICE_TTL);
            when(refreshTokens.issue(eq(USER_ID), eq(tenantId), any(), eq(DEVICE_TTL))).thenReturn(NEW_REFRESH);
            when(sessions.rotateOnRefresh(eq(loginSession), eq(OLD_REFRESH), eq(NEW_ACCESS), eq(NEW_REFRESH),
                eq(DEVICE_TTL)))
                .thenReturn(new LoginSessionRotationResult(11L, Instant.now().plus(DEVICE_TTL)));
            if (tenantId != null) {
                membership.setId(21L);
                membership.setTenantId(tenantId);
                membership.setStatus(CommonStatus.ENABLED.getCode());
                when(members.findByTenantIdAndUserId(tenantId, USER_ID)).thenReturn(membership);
            }
            service = new SysAuthService(mock(SysIdentityRepository.class), roles, mock(SysTenantRepository.class),
                members,
                mock(SysUserPositionRepository.class), users, mock(SysIdentityService.class),
                mock(SysImpersonationSessionService.class),
                sessions, menus, mock(SysOAuthLoginService.class),
                mock(SysSettingValueService.class), mock(SysTenantService.class),
                mock(SysUserDeptService.class),
                mock(SysUserOrgService.class), mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class),
                mock(org.springframework.context.ApplicationEventPublisher.class),
                mock(org.springframework.security.crypto.password.PasswordEncoder.class),
                mock(BehaviorCaptchaManager.class),
                mock(CaptchaPassTokenManager.class), mock(LoginLockManager.class),
                mock(OAuthBindTokenManager.class), mock(PowChallengeManager.class),
                mock(PreAuthTokenManager.class), refreshTokens, sessionCache,
            userCache, mock(LoginLogRecorder.class),
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());
        }

        private void prepareRebuild() {
            when(userCache.refreshOrRebuild(eq(USER_ID), isNull(), any(), any()))
                .thenAnswer(call -> {
                    UserContext rebuilt = context(USER_ID, "fresh-role");
                    Function<UserContext, List<String>> permissionLoader = call.getArgument(3);
                    permissionLoader.apply(rebuilt);
                    return rebuilt;
                });
            when(menus.listGrantedPermissions(USER_ID, List.of("fresh-role"), null)).thenReturn(List.of("fresh"));
        }

        private SysAuthTokenVO refresh() {
            SysAuthRefreshDTO dto = new SysAuthRefreshDTO();
            dto.setRefreshToken(OLD_REFRESH);
            try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
                stp.when(StpUtil::getTokenValue).thenReturn(NEW_ACCESS);
                if (logoutFails) {
                    stp.when(() -> StpUtil.logoutByTokenValue(NEW_ACCESS))
                        .thenThrow(new IllegalStateException("logout failed"));
                }
                return service.refreshToken(dto);
            }
        }
    }
}
