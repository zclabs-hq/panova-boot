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
import cn.dev33.satoken.stp.parameter.SaLoginParameter;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaManager;
import cn.zclabs.panova.infrastructure.security.captcha.PowChallengeManager;
import cn.zclabs.panova.infrastructure.security.impersonation.ImpersonationAuditHook;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.infrastructure.security.session.RequestPermissionCache;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.CaptchaPassTokenManager;
import cn.zclabs.panova.infrastructure.security.token.OAuthBindTokenManager;
import cn.zclabs.panova.infrastructure.security.token.PreAuthTokenManager;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthCaptchaAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthLoginDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthOAuthLoginDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthSelectTenantDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthSwitchTenantDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysLoginSessionRecordDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthTokenVO.PreviousLogin;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.enums.LoginCaptchaType;
import cn.zclabs.panova.modules.system.domain.event.TenantSwitchedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.IpBlockSetting;
import cn.zclabs.panova.modules.system.domain.setting.LoginCaptchaSetting;
import cn.zclabs.panova.modules.system.domain.setting.LoginLockSetting;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 核对登录失败的令牌补偿，以及工作区切换成功和失败时的请求身份归属
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
class SysAuthServiceTest {

    /** 测试用户 ID */
    private static final long USER_ID = 7L;

    /** 本次登录签发的访问令牌 */
    private static final String ACCESS_TOKEN = "access-token";

    /** 本次登录签发的刷新令牌 */
    private static final String REFRESH_TOKEN = "refresh-token";

    @AfterEach
    void clearTenant() {
        UserContextHolder.clear();
        RequestPermissionCache.clear();
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void switchFailureRestoresRequestIdentityEvenWhenCleanupFails() {
        SysUserRepository users = mock(SysUserRepository.class);
        SysRoleRepository roles = mock(SysRoleRepository.class);
        SysMenuService menus = mock(SysMenuService.class);
        SysTenantUserRepository members = mock(SysTenantUserRepository.class);
        SysLoginSessionService logins = mock(SysLoginSessionService.class);
        UserContextCache userCache = mock(UserContextCache.class);
        SessionContextCache sessions = mock(SessionContextCache.class);
        RefreshTokenManager refresh = mock(RefreshTokenManager.class);
        SysAuthService service = new SysAuthService(mock(SysIdentityRepository.class), roles,
            mock(SysTenantRepository.class),
            members, mock(SysUserPositionRepository.class), users,
            mock(SysIdentityService.class), mock(SysImpersonationSessionService.class), logins, menus,
            mock(SysOAuthLoginService.class), mock(SysSettingValueService.class),
            mock(SysTenantService.class), mock(SysUserDeptService.class),
            mock(SysUserOrgService.class),
            mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class),
            mock(ApplicationEventPublisher.class),
            mock(PasswordEncoder.class), mock(BehaviorCaptchaManager.class), mock(CaptchaPassTokenManager.class),
            mock(LoginLockManager.class),
            mock(OAuthBindTokenManager.class), mock(PowChallengeManager.class),
            mock(PreAuthTokenManager.class), refresh, sessions,
            userCache, mock(LoginLogRecorder.class),
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());

        // 两个租户使用不同的角色和权限，用于核对切换失败后当前请求采用哪一份
        UserContext.Session previous = UserContext.Session.tenant(10L, 100L, null, null, null)
            .withDeviceType(LoginDevice.WEB.name());
        UserContext previousUser = context("旧角色").withSession(previous);
        UserContext targetUser = context("新角色");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        RequestPermissionCache.bind(ACCESS_TOKEN, USER_ID, 10L);
        RequestPermissionCache.current().permissions(List.of("old:permission"));
        UserContextHolder.set(previousUser);
        SysTenantUser membership = SysTenantUser.builder().id(200L).userId(USER_ID).tenantId(20L).status(1).build();
        when(members.findByTenantIdAndUserId(20L, USER_ID)).thenReturn(membership);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.ENABLED.getCode());
        when(users.findById(USER_ID)).thenReturn(user);
        when(userCache.loadAndSave(eq(20L), any())).thenReturn(targetUser);
        when(menus.listGrantedPermissions(eq(USER_ID), any(), eq(20L))).thenReturn(List.of("new:permission"));
        when(logins.refreshTtl(LoginDevice.WEB, false)).thenReturn(Duration.ofHours(1));
        when(refresh.issue(USER_ID, 20L, LoginDevice.WEB.name(), Duration.ofHours(1))).thenReturn(REFRESH_TOKEN);

        // 登录记录切换失败后，恢复会话缓存、清理目标租户缓存及作废新刷新令牌也失败
        doThrow(new IllegalStateException("rotate failed"))
            .when(logins).rotateOnSwitchTenant(eq(ACCESS_TOKEN), eq(REFRESH_TOKEN), eq(20L), eq(200L));
        doThrow(new IllegalStateException("restore failed"))
            .when(sessions).save(eq(ACCESS_TOKEN), eq(previous));
        doThrow(new IllegalStateException("evict failed")).when(userCache).evict(USER_ID, 20L);
        doThrow(new IllegalStateException("revoke failed")).when(refresh).revoke(REFRESH_TOKEN);
        SysAuthSwitchTenantDTO dto = new SysAuthSwitchTenantDTO();
        dto.setTenantId(20L);

        // 对外保留登录记录切换失败的原异常，恢复与清理失败附在原异常上
        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            IllegalStateException failure = assertThrows(IllegalStateException.class, () -> service.switchTenant(dto));
            assertEquals("rotate failed", failure.getMessage());
            assertEquals(3, failure.getSuppressed().length);
        }

        // 即使会话缓存恢复失败，当前请求仍应恢复旧租户的身份与权限
        assertSame(previousUser, UserContextHolder.peek());
        assertEquals(10L, RequestPermissionCache.current().getTenantId());
        assertEquals(List.of("old:permission"), RequestPermissionCache.current().permissions().orElseThrow());
        verify(sessions).evict(ACCESS_TOKEN);
    }

    private static UserContext context(String role) {
        return new UserContext(USER_ID, "admin", "管理员", null, null,
            List.of(), List.of(role), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }

    @Test
    void switchSuccessReplacesRequestWorkspaceAndPermissions() {
        SwitchSetup setup = prepareSwitch();
        setup.request().invalidateAuthorization();
        SysAuthSwitchTenantDTO dto = new SysAuthSwitchTenantDTO();
        dto.setTenantId(20L);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            setup.service().switchTenant(dto);
        }

        assertEquals(20L, UserContextHolder.peekSession().tenantId());
        assertEquals(200L, UserContextHolder.peekSession().tenantUserId());
        assertEquals(LoginDevice.WEB.name(), UserContextHolder.peekSession().deviceType());
        assertEquals(List.of("新角色"), UserContextHolder.peek().roleCodes());
        assertEquals(20L, setup.request().getTenantId());
        assertEquals(List.of("new:permission"), setup.request().permissions().orElseThrow());
        assertTrue(setup.request().authorizationValid());
        verify(setup.sessions()).save(eq(ACCESS_TOKEN), any(UserContext.Session.class));
    }

    @Test
    void switchPrecheckFailureKeepsPreviousRequestIdentity() {
        SwitchSetup setup = prepareSwitch();
        when(setup.members().findByTenantIdAndUserId(20L, USER_ID)).thenReturn(null);
        setup.request().invalidateAuthorization();
        SysAuthSwitchTenantDTO dto = new SysAuthSwitchTenantDTO();
        dto.setTenantId(20L);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            assertThrows(RuntimeException.class, () -> setup.service().switchTenant(dto));
        }

        assertEquals(10L, UserContextHolder.peekSession().tenantId());
        assertEquals(10L, setup.request().getTenantId());
        assertFalse(setup.request().authorizationValid());
        verify(setup.sessions(), never()).save(eq(ACCESS_TOKEN), any(UserContext.Session.class));
    }

    @Test
    void postRotationFailureKeepsCommittedTargetIdentity() {
        SwitchSetup setup = prepareSwitch();
        doThrow(new IllegalStateException("event failed")).when(setup.events())
            .publishEvent(any(TenantSwitchedEvent.class));
        SysAuthSwitchTenantDTO dto = new SysAuthSwitchTenantDTO();
        dto.setTenantId(20L);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            IllegalStateException failure = assertThrows(IllegalStateException.class,
                () -> setup.service().switchTenant(dto));
            assertEquals("event failed", failure.getMessage());
        }

        assertEquals(20L, UserContextHolder.peekSession().tenantId());
        assertEquals(20L, setup.request().getTenantId());
        assertEquals(List.of("新角色"), UserContextHolder.peek().roleCodes());
        verify(setup.userCache(), never()).evict(USER_ID, 20L);
    }

    private SwitchSetup prepareSwitch() {
        SysUserRepository users = mock(SysUserRepository.class);
        SysRoleRepository roles = mock(SysRoleRepository.class);
        SysMenuService menus = mock(SysMenuService.class);
        SysTenantUserRepository members = mock(SysTenantUserRepository.class);
        SysLoginSessionService logins = mock(SysLoginSessionService.class);
        UserContextCache userCache = mock(UserContextCache.class);
        SessionContextCache sessions = mock(SessionContextCache.class);
        RefreshTokenManager refresh = mock(RefreshTokenManager.class);
        ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
        LoginLogRecorder recorder = mock(LoginLogRecorder.class);
        SysAuthService service = new SysAuthService(mock(SysIdentityRepository.class), roles,
            mock(SysTenantRepository.class),
            members, mock(SysUserPositionRepository.class), users,
            mock(SysIdentityService.class), mock(SysImpersonationSessionService.class), logins, menus,
            mock(SysOAuthLoginService.class), mock(SysSettingValueService.class),
            mock(SysTenantService.class), mock(SysUserDeptService.class),
            mock(SysUserOrgService.class),
            mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class), events,
            mock(PasswordEncoder.class),
            mock(BehaviorCaptchaManager.class), mock(CaptchaPassTokenManager.class), mock(LoginLockManager.class),
            mock(OAuthBindTokenManager.class), mock(PowChallengeManager.class),
            mock(PreAuthTokenManager.class), refresh, sessions,
            userCache, recorder,
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());
        UserContext.Session previous = UserContext.Session.tenant(10L, 100L, null, null, null)
            .withDeviceType(LoginDevice.WEB.name());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        RequestPermissionCache.bind(ACCESS_TOKEN, USER_ID, 10L);
        RequestPermissionCache request = RequestPermissionCache.current();
        request.permissions(List.of("old:permission"));
        UserContextHolder.set(context("旧角色").withSession(previous));
        when(members.findByTenantIdAndUserId(20L, USER_ID)).thenReturn(
            SysTenantUser.builder().id(200L).userId(USER_ID).tenantId(20L).status(1).build());
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.ENABLED.getCode());
        when(users.findById(USER_ID)).thenReturn(user);
        when(userCache.loadAndSave(eq(20L), any())).thenReturn(context("新角色"));
        when(menus.listGrantedPermissions(eq(USER_ID), any(), eq(20L))).thenReturn(List.of("new:permission"));
        when(logins.refreshTtl(LoginDevice.WEB, false)).thenReturn(Duration.ofHours(1));
        when(refresh.issue(USER_ID, 20L, LoginDevice.WEB.name(), Duration.ofHours(1))).thenReturn(REFRESH_TOKEN);
        return new SwitchSetup(service, members, sessions, userCache, events, request, logins, refresh, recorder);
    }

    /**
     * 工作区切换测试使用的服务及可观察依赖
     *
     * @param service 被测服务
     * @param members 成员关系仓储
     * @param sessions 会话缓存
     * @param userCache 用户缓存
     * @param events 事件发布器
     * @param request 本请求权限缓存
     * @param logins 登录会话服务
     * @param refresh 刷新令牌管理器
     * @param recorder 登录日志记录器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private record SwitchSetup(SysAuthService service, SysTenantUserRepository members,
                               SessionContextCache sessions, UserContextCache userCache,
                               ApplicationEventPublisher events, RequestPermissionCache request,
                               SysLoginSessionService logins, RefreshTokenManager refresh, LoginLogRecorder recorder) {
    }

    @ParameterizedTest
    @EnumSource(LoginDevice.class)
    void logoutRecordsOriginalSessionDevice(LoginDevice device) {
        SwitchSetup setup = prepareSwitch();
        when(setup.logins().getActiveByAccessToken(ACCESS_TOKEN)).thenReturn(
            SysLoginSession.builder().id(11L).loginDevice(device.name()).build());

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::isLogin).thenReturn(true);
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            setup.service().logout(null);
        }

        ArgumentCaptor<LoginLogRecorder.Session> record = ArgumentCaptor.forClass(LoginLogRecorder.Session.class);
        verify(setup.recorder()).loggedOut(record.capture());
        assertEquals(device.name(), record.getValue().loginDevice());
    }

    /**
     * 拒绝代入会话发起的租户切换，保留原会话缓存和登录记录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Test
    void switchTenantRejectsImpersonationSession() {
        SwitchSetup setup = prepareSwitch();
        UserContext.Session impersonation = UserContext.Session.tenant(10L, 100L, null, null, null)
            .withDeviceType(ImpersonationAuditHook.DEVICE_TYPE_IMPERSONATION);
        UserContextHolder.set(context("旧角色").withSession(impersonation));
        SysAuthSwitchTenantDTO dto = new SysAuthSwitchTenantDTO();
        dto.setTenantId(20L);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            assertThrows(BizException.class, () -> setup.service().switchTenant(dto));
        }

        verify(setup.sessions(), never()).save(eq(ACCESS_TOKEN), any(UserContext.Session.class));
        verify(setup.logins(), never()).rotateOnSwitchTenant(any(), any(), any(), any());
    }

    /**
     * 切换租户时新刷新令牌沿用当前会话是否记住登录
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Test
    void switchKeepsRememberedSessionRefreshTtl() {
        SwitchSetup setup = prepareSwitch();
        SysLoginSession current = SysLoginSession.builder()
            .id(11L)
            .userId(USER_ID)
            .loginDevice(LoginDevice.WEB.name())
            .rememberMe(1)
            .build();
        when(setup.logins().getActiveByAccessToken(ACCESS_TOKEN)).thenReturn(current);
        when(setup.logins().refreshTtl(LoginDevice.WEB, true)).thenReturn(Duration.ofDays(7));
        when(setup.refresh().issue(USER_ID, 20L, LoginDevice.WEB.name(), Duration.ofDays(7))).thenReturn("remembered-refresh");
        SysAuthSwitchTenantDTO dto = new SysAuthSwitchTenantDTO();
        dto.setTenantId(20L);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getLoginIdAsLong).thenReturn(USER_ID);
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            setup.service().switchTenant(dto);
        }

        verify(setup.logins()).rotateOnSwitchTenant(ACCESS_TOKEN, "remembered-refresh", 20L, 200L);
    }

    /**
     * 访问令牌已经写出后，会话持久化失败要退出登录、作废刷新令牌并清掉本次缓存
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @Test
    void loginRevokesIssuedTokenWhenSessionPersistenceFails() {
        SysUserRepository sysUserRepository = mock(SysUserRepository.class);
        SysRoleRepository sysRoleRepository = mock(SysRoleRepository.class);
        SysLoginSessionService sysLoginSessionService = mock(SysLoginSessionService.class);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        RefreshTokenManager refreshTokenManager = mock(RefreshTokenManager.class);
        UserContextCache userContextCache = mock(UserContextCache.class);
        when(userContextCache.loadAndSave(isNull(), any())).thenReturn(context("PLATFORM_ADMIN"));
        SessionContextCache sessionContextCache = mock(SessionContextCache.class);
        LoginLogRecorder loginLogRecorder = mock(LoginLogRecorder.class);
        SysIdentityRepository sysIdentityRepository = mock(SysIdentityRepository.class);

        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.ENABLED.getCode());
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(identity.getCredential()).thenReturn("hash");
        when(identity.getUserId()).thenReturn(USER_ID);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.ACCOUNT, "admin")).thenReturn(identity);
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        when(sysRoleRepository.existsEnabledPlatformRoleByUserId(USER_ID)).thenReturn(true);
        when(sysLoginSessionService.refreshTtl(any(), anyBoolean())).thenReturn(Duration.ofHours(1));
        when(refreshTokenManager.issue(eq(USER_ID), isNull(), eq(LoginDevice.WEB.name()), eq(Duration.ofHours(1))))
            .thenReturn(REFRESH_TOKEN);
        when(sysLoginSessionService.recordLogin(any())).thenThrow(new IllegalStateException("persist failed"));
        SysSettingValueService settings = mock(SysSettingValueService.class);
        when(settings.getPlatformIpBlockSetting()).thenReturn(IpBlockSetting.defaultSetting());
        when(settings.getPlatformLoginCaptchaSetting()).thenReturn(new LoginCaptchaSetting(false, 100000, 5, 3, 10, 15,
            List.of(LoginCaptchaType.SLIDER), List.of(LoginCaptchaType.WORD_IMAGE_CLICK), 2));

        SysAuthService service = new SysAuthService(
            sysIdentityRepository,
            sysRoleRepository,
            mock(SysTenantRepository.class),
            mock(SysTenantUserRepository.class),
            mock(SysUserPositionRepository.class),
            sysUserRepository,
            mock(SysIdentityService.class),
            mock(SysImpersonationSessionService.class),
            sysLoginSessionService,
            mock(SysMenuService.class),
            mock(SysOAuthLoginService.class),
            settings,
            mock(SysTenantService.class),
            mock(SysUserDeptService.class),
            mock(SysUserOrgService.class),
            mock(SysUserPreferenceService.class),
            mock(SysVerifyCodeService.class),
            mock(ApplicationEventPublisher.class),
            passwordEncoder,
            mock(BehaviorCaptchaManager.class),
            mock(CaptchaPassTokenManager.class), mock(LoginLockManager.class),
            mock(OAuthBindTokenManager.class), mock(PowChallengeManager.class), mock(PreAuthTokenManager.class),
            refreshTokenManager, sessionContextCache,
            userContextCache, loginLogRecorder,
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());

        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setAccount("admin");
        loginDTO.setPassword("secret");
        loginDTO.setLoginDevice(LoginDevice.WEB.name());

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);

            IllegalStateException ex = assertThrows(IllegalStateException.class, () -> service.login(loginDTO));

            assertEquals("persist failed", ex.getMessage());
            stp.verify(() -> StpUtil.logoutByTokenValue(ACCESS_TOKEN));
        }
        verify(refreshTokenManager).revoke(REFRESH_TOKEN);
        verify(sessionContextCache).evict(ACCESS_TOKEN);
        verify(userContextCache).evict(USER_ID, null);
        verify(loginLogRecorder, never()).loginSucceeded(any(), any());
    }

    /**
     * 登录时先按登录端和平台策略确定是否记住登录，刷新令牌有效期和登录记录使用同一个结果
     *
     * @param device 登录端类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    @ParameterizedTest
    @EnumSource(value = LoginDevice.class, names = {"WEB", "MINI_PROGRAM"})
    void loginUsesEffectiveRememberMeForRefreshTokenAndSessionRecord(LoginDevice device) {
        boolean rememberMe = device == LoginDevice.WEB;
        SysLoginSessionService sysLoginSessionService = mock(SysLoginSessionService.class);
        RefreshTokenManager refreshTokenManager = mock(RefreshTokenManager.class);
        UserContextCache userContextCache = mock(UserContextCache.class);
        when(userContextCache.loadAndSave(isNull(), any())).thenReturn(context("PLATFORM_ADMIN"));
        SysIdentityRepository sysIdentityRepository = mock(SysIdentityRepository.class);
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(identity.getCredential()).thenReturn("hash");
        when(identity.getUserId()).thenReturn(USER_ID);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.ACCOUNT, "admin")).thenReturn(identity);
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.ENABLED.getCode());
        SysUserRepository sysUserRepository = mock(SysUserRepository.class);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        SysRoleRepository sysRoleRepository = mock(SysRoleRepository.class);
        when(sysRoleRepository.existsEnabledPlatformRoleByUserId(USER_ID)).thenReturn(true);
        when(sysLoginSessionService.shouldRememberLogin(device, true)).thenReturn(rememberMe);
        when(sysLoginSessionService.refreshTtl(device, rememberMe)).thenReturn(Duration.ofDays(7));
        when(refreshTokenManager.issue(USER_ID, null, device.name(), Duration.ofDays(7))).thenReturn(REFRESH_TOKEN);
        PreviousLogin previousLogin = new PreviousLogin(
            Instant.parse("2026-11-18T10:42:00Z"), "1.1.1.1", "Australia|Queensland|Brisbane");
        when(sysLoginSessionService.recordLogin(any())).thenReturn(previousLogin);
        SysSettingValueService settings = mock(SysSettingValueService.class);
        when(settings.getPlatformIpBlockSetting()).thenReturn(IpBlockSetting.defaultSetting());
        when(settings.getPlatformLoginCaptchaSetting()).thenReturn(new LoginCaptchaSetting(false, 100000, 5, 3, 10, 15,
            List.of(LoginCaptchaType.SLIDER), List.of(LoginCaptchaType.WORD_IMAGE_CLICK), 2));

        SysAuthService service = new SysAuthService(
            sysIdentityRepository, sysRoleRepository, mock(SysTenantRepository.class),
            mock(SysTenantUserRepository.class), mock(SysUserPositionRepository.class), sysUserRepository,
            mock(SysIdentityService.class), mock(SysImpersonationSessionService.class), sysLoginSessionService,
            mock(SysMenuService.class), mock(SysOAuthLoginService.class), settings,
            mock(SysTenantService.class), mock(SysUserDeptService.class),
            mock(SysUserOrgService.class), mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class),
            mock(ApplicationEventPublisher.class), passwordEncoder, mock(BehaviorCaptchaManager.class),
            mock(CaptchaPassTokenManager.class), mock(LoginLockManager.class), mock(OAuthBindTokenManager.class),
            mock(PowChallengeManager.class),
            mock(PreAuthTokenManager.class), refreshTokenManager, mock(SessionContextCache.class),
            userContextCache, mock(LoginLogRecorder.class),
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());

        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setAccount("admin");
        loginDTO.setPassword("secret");
        loginDTO.setRememberMe(true);
        loginDTO.setLoginDevice(device.name());

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            var result = service.login(loginDTO);
            assertEquals(REFRESH_TOKEN, result.getRefreshToken());
            assertEquals(previousLogin, result.getPreviousLogin());
        }

        ArgumentCaptor<SysLoginSessionRecordDTO> record = ArgumentCaptor.forClass(SysLoginSessionRecordDTO.class);
        verify(sysLoginSessionService).recordLogin(record.capture());
        assertEquals(rememberMe, record.getValue().rememberMe());
        assertEquals(device, record.getValue().device());
    }

    @Test
    void miniProgramMultiTenantLoginCreatesTheSelectedTenantSession() {
        SysUserRepository users = mock(SysUserRepository.class);
        SysIdentityRepository identities = mock(SysIdentityRepository.class);
        SysTenantUserRepository members = mock(SysTenantUserRepository.class);
        SysTenantRepository tenants = mock(SysTenantRepository.class);
        SysTenantService tenantService = mock(SysTenantService.class);
        SysLoginSessionService logins = mock(SysLoginSessionService.class);
        SysOAuthLoginService oauth = mock(SysOAuthLoginService.class);
        PreAuthTokenManager preAuth = mock(PreAuthTokenManager.class);
        RefreshTokenManager refresh = mock(RefreshTokenManager.class);
        UserContextCache userCache = mock(UserContextCache.class);
        SessionContextCache sessions = mock(SessionContextCache.class);
        SysSettingValueService settings = mock(SysSettingValueService.class);
        when(settings.getPlatformIpBlockSetting()).thenReturn(IpBlockSetting.defaultSetting());
        // 仍绑定停用的平台角色时，登录应继续按有效租户成员关系选择工作区
        SysRoleRepository roles = mock(SysRoleRepository.class);
        when(roles.existsPlatformRoleByUserId(USER_ID)).thenReturn(true);
        SysAuthService service = new SysAuthService(identities, roles,
            tenants,
            members, mock(SysUserPositionRepository.class), users,
            mock(SysIdentityService.class), mock(SysImpersonationSessionService.class), logins,
            mock(SysMenuService.class),
            oauth, settings,
            tenantService, mock(SysUserDeptService.class), mock(SysUserOrgService.class),
            mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class),
            mock(ApplicationEventPublisher.class), mock(PasswordEncoder.class), mock(BehaviorCaptchaManager.class),
            mock(CaptchaPassTokenManager.class), mock(LoginLockManager.class), mock(OAuthBindTokenManager.class),
            mock(PowChallengeManager.class),
            preAuth, refresh, sessions,
            userCache, mock(LoginLogRecorder.class), new SysAuthCaptchaAssemblerImpl(),
            new SysIdentityAssemblerImpl());

        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.ENABLED.getCode());
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(identity.getUserId()).thenReturn(USER_ID);
        when(users.findById(USER_ID)).thenReturn(user);
        when(identities.findVerifiedByTypeAndIdentifier(IdentityType.WECHAT, "union")).thenReturn(identity);
        when(oauth.exchangeLogin(IdentityType.WECHAT, "mini-code", "mini-state", "MINI_PROGRAM"))
            .thenReturn(new OAuthUserProfileDTO("union", null, Map.of()));
        SysTenantUser first = SysTenantUser.builder().id(200L).tenantId(20L).userId(USER_ID)
            .status(CommonStatus.ENABLED.getCode()).build();
        SysTenantUser second = SysTenantUser.builder().id(300L).tenantId(30L).userId(USER_ID)
            .status(CommonStatus.ENABLED.getCode()).build();
        when(members.findActiveByUserId(USER_ID)).thenReturn(List.of(first, second));
        when(tenants.findUsableNameMapByIds(List.of(20L, 30L))).thenReturn(Map.of(20L, "租户甲", 30L, "租户乙"));
        when(members.findByTenantIdAndUserId(20L, USER_ID)).thenReturn(first);
        when(preAuth.issue(USER_ID)).thenReturn("pre-auth");
        when(preAuth.consume("pre-auth")).thenReturn(Optional.of(USER_ID));
        Duration miniTtl = Duration.ofHours(8);
        when(logins.shouldRememberLogin(LoginDevice.MINI_PROGRAM, true)).thenReturn(false);
        when(logins.refreshTtl(LoginDevice.MINI_PROGRAM, false)).thenReturn(miniTtl);
        when(refresh.issue(USER_ID, 20L, "MINI_PROGRAM", miniTtl)).thenReturn(REFRESH_TOKEN);
        when(userCache.loadAndSave(eq(20L), any())).thenReturn(context("TENANT_ADMIN"));
        PreviousLogin previousLogin = new PreviousLogin(
            Instant.parse("2026-11-18T10:42:00Z"), "1.1.1.1", "Australia|Queensland|Brisbane");
        when(logins.recordLogin(any())).thenReturn(previousLogin);
        SysAuthOAuthLoginDTO login = new SysAuthOAuthLoginDTO();
        login.setCode("mini-code");
        login.setState("mini-state");
        login.setLoginDevice("MINI_PROGRAM");
        login.setRememberMe(true);

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            stp.when(StpUtil::getTokenValue).thenReturn(ACCESS_TOKEN);
            var pending = service.oauthLogin(IdentityType.WECHAT, login);
            assertTrue(pending.isRequireTenantSelection());
            assertEquals("pre-auth", pending.getPreAuthToken());
            verify(tenants).findUsableNameMapByIds(List.of(20L, 30L));
            assertEquals(List.of(20L, 30L), pending.getTenantOptions().stream()
                .map(option -> option.getTenantId()).toList());
            assertNull(pending.getAccessToken());
            assertNull(pending.getRefreshToken());
            assertNull(pending.getPreviousLogin());
            verify(logins, never()).recordLogin(any());
            stp.verifyNoInteractions();

            SysAuthSelectTenantDTO selection = new SysAuthSelectTenantDTO();
            selection.setPreAuthToken(pending.getPreAuthToken());
            selection.setTenantId(20L);
            selection.setLoginDevice(login.getLoginDevice());
            selection.setRememberMe(login.isRememberMe());
            var token = service.completeTenantLogin(selection);
            assertEquals(ACCESS_TOKEN, token.getAccessToken());
            assertEquals(REFRESH_TOKEN, token.getRefreshToken());
            assertEquals(previousLogin, token.getPreviousLogin());
            ArgumentCaptor<SaLoginParameter> parameter = ArgumentCaptor.forClass(SaLoginParameter.class);
            stp.verify(() -> StpUtil.login(eq(USER_ID), parameter.capture()));
            assertEquals("MINI_PROGRAM", parameter.getValue().getDeviceType());
        }

        ArgumentCaptor<SysLoginSessionRecordDTO> record = ArgumentCaptor.forClass(SysLoginSessionRecordDTO.class);
        verify(logins).recordLogin(record.capture());
        assertEquals(LoginDevice.MINI_PROGRAM, record.getValue().device());
        assertFalse(record.getValue().rememberMe());
        assertEquals(UserContext.Session.tenant(20L, 200L, null, null, null).withDeviceType("MINI_PROGRAM"),
            record.getValue().sessionContext());
        assertEquals(20L, UserContextHolder.peekSession().tenantId());
        verify(refresh).issue(USER_ID, 20L, "MINI_PROGRAM", miniTtl);
        verify(preAuth).consume("pre-auth");
        verify(tenantService).getActiveTenantOrThrow(20L);
        verify(sessions).save(ACCESS_TOKEN, record.getValue().sessionContext());
    }

    /**
     * 账号不存在时仍比对一次假凭据，并按普通登录失败返回
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Test
    void unknownAccountStillComparesDummyCredential() {
        PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
        when(passwordEncoder.encode(any())).thenReturn("dummy-hash");
        LoginLockManager loginLockManager = mock(LoginLockManager.class);
        when(loginLockManager.recordFailure(any(), any(), anyInt(), any(), any()))
            .thenReturn(new LoginLockManager.FailureStatus(5, 60));
        SysSettingValueService settings = mock(SysSettingValueService.class);
        when(settings.getPlatformIpBlockSetting()).thenReturn(IpBlockSetting.defaultSetting());
        when(settings.getPlatformLoginCaptchaSetting()).thenReturn(new LoginCaptchaSetting(false, 100000, 5, 3, 10, 15,
            List.of(LoginCaptchaType.SLIDER), List.of(LoginCaptchaType.WORD_IMAGE_CLICK), 2));
        when(settings.getPlatformLoginLockSetting()).thenReturn(new LoginLockSetting(15, 5, 15, 1440));
        SysUserRepository sysUserRepository = mock(SysUserRepository.class);

        SysAuthService service = new SysAuthService(
            mock(SysIdentityRepository.class), mock(SysRoleRepository.class), mock(SysTenantRepository.class),
            mock(SysTenantUserRepository.class), mock(SysUserPositionRepository.class), sysUserRepository,
            mock(SysIdentityService.class), mock(SysImpersonationSessionService.class),
            mock(SysLoginSessionService.class),
            mock(SysMenuService.class), mock(SysOAuthLoginService.class),
            settings, mock(SysTenantService.class),
            mock(SysUserDeptService.class),
            mock(SysUserOrgService.class), mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class),
            mock(ApplicationEventPublisher.class), passwordEncoder, mock(BehaviorCaptchaManager.class),
            mock(CaptchaPassTokenManager.class), loginLockManager, mock(OAuthBindTokenManager.class),
            mock(PowChallengeManager.class),
            mock(PreAuthTokenManager.class), mock(RefreshTokenManager.class), mock(SessionContextCache.class),
            mock(UserContextCache.class), mock(LoginLogRecorder.class),
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());

        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setAccount("nobody");
        loginDTO.setPassword("secret");

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verify(passwordEncoder).matches("secret", "dummy-hash");
        verify(sysUserRepository, never()).findById(any());
    }
}
