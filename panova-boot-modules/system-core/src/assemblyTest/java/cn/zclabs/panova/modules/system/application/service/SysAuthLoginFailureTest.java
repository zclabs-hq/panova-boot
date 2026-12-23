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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.log.login.LoginLogRecorder;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptcha;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaManager;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaTrack;
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaVerifyResult;
import cn.zclabs.panova.infrastructure.security.captcha.PowChallenge;
import cn.zclabs.panova.infrastructure.security.captcha.PowChallengeManager;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager.FailureStatus;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.CaptchaPassTokenManager;
import cn.zclabs.panova.infrastructure.security.token.OAuthBindTokenManager;
import cn.zclabs.panova.infrastructure.security.token.PreAuthTokenManager;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodeManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodePurpose;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthCaptchaAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthBehaviorCaptchaVerifyDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthLoginCodeSendDTO;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthLoginDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysBehaviorCaptchaVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysCaptchaPassVO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysPowChallengeVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.IpAllowScope;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthRefreshDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysTenantUser;
import cn.zclabs.panova.modules.system.domain.enums.LoginCaptchaType;
import cn.zclabs.panova.modules.system.domain.setting.IpAllowSetting;
import cn.zclabs.panova.modules.system.domain.setting.IpBlockSetting;
import cn.zclabs.panova.modules.system.domain.setting.LoginCaptchaSetting;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginLockSetting;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 登录失败计数、锁定拦截、自动安全校验、行为验证码阈值与成功清零测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
class SysAuthLoginFailureTest {

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 1L;

    /**
     * 默认登录身份类型下的失败计数身份
     */
    private static final String SUBJECT = "ACCOUNT:admin";

    /**
     * 测试使用的登录安全校验数据
     */
    private static final String POW_PAYLOAD = "pow-payload";

    /**
     * 测试中没有请求上下文，取不到客户端 IP
     */
    private static final String CLIENT_IP = null;

    /**
     * 测试使用的验证码通行令牌
     */
    private static final String CAPTCHA_TOKEN = "captcha-token";

    /**
     * 邮箱验证码登录的失败计数身份，地址为存储格式
     */
    private static final String EMAIL_SUBJECT = "EMAIL:user@example.com";

    /**
     * 用户仓储
     */
    private SysUserRepository sysUserRepository;

    /**
     * 登录身份服务
     */
    private SysIdentityService sysIdentityService;

    /**
     * 登录身份仓储
     */
    private SysIdentityRepository sysIdentityRepository;

    /**
     * 密码校验
     */
    private PasswordEncoder passwordEncoder;

    /**
     * 失败计数与锁定
     */
    private LoginLockManager loginLockManager;

    /**
     * 平台设置，提供登录失败锁定策略
     */
    private SysSettingValueService sysSettingValueService;

    /**
     * 生成校验参数并检查计算结果
     */
    private PowChallengeManager powChallengeManager;

    /**
     * 行为验证码生成与校验
     */
    private BehaviorCaptchaManager behaviorCaptchaManager;

    /**
     * 验证码通行令牌
     */
    private CaptchaPassTokenManager captchaPassTokenManager;

    /**
     * 登录验证码的签发与校验
     */
    private SysVerifyCodeService sysVerifyCodeService;

    /**
     * 扫码账号的待绑定令牌
     */
    private OAuthBindTokenManager oauthBindTokenManager;

    /**
     * 角色仓储
     */
    private SysRoleRepository sysRoleRepository;

    /**
     * 租户成员仓储
     */
    private SysTenantUserRepository sysTenantUserRepository;

    /**
     * 登录会话服务
     */
    private SysLoginSessionService sysLoginSessionService;

    /**
     * 刷新令牌管理
     */
    private RefreshTokenManager refreshTokenManager;

    /**
     * 登录日志记录器
     */
    private LoginLogRecorder loginLogRecorder;

    /**
     * 被测对象
     */
    private SysAuthService service;

    @BeforeEach
    void setUp() {
        sysUserRepository = mock(SysUserRepository.class);
        sysIdentityService = mock(SysIdentityService.class);
        sysIdentityRepository = mock(SysIdentityRepository.class);
        sysRoleRepository = mock(SysRoleRepository.class);
        sysTenantUserRepository = mock(SysTenantUserRepository.class);
        sysLoginSessionService = mock(SysLoginSessionService.class);
        refreshTokenManager = mock(RefreshTokenManager.class);
        passwordEncoder = mock(PasswordEncoder.class);
        loginLockManager = mock(LoginLockManager.class);
        sysSettingValueService = mock(SysSettingValueService.class);
        powChallengeManager = mock(PowChallengeManager.class);
        behaviorCaptchaManager = mock(BehaviorCaptchaManager.class);
        captchaPassTokenManager = mock(CaptchaPassTokenManager.class);
        sysVerifyCodeService = mock(SysVerifyCodeService.class);
        oauthBindTokenManager = mock(OAuthBindTokenManager.class);
        loginLogRecorder = mock(LoginLogRecorder.class);
        when(sysSettingValueService.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting());
        when(sysSettingValueService.getPlatformLoginLockSetting()).thenReturn(LoginLockSetting.defaultSetting());
        when(sysSettingValueService.getPlatformLoginCaptchaSetting()).thenReturn(LoginCaptchaSetting.defaultSetting());
        when(sysSettingValueService.getPlatformIpBlockSetting()).thenReturn(IpBlockSetting.defaultSetting());
        when(powChallengeManager.verify(POW_PAYLOAD)).thenReturn(true);
        when(loginLockManager.recordFailure(any(), any(), anyInt(), any(), any())).thenReturn(new FailureStatus(4, 900L));
        service = new SysAuthService(sysIdentityRepository, sysRoleRepository,
            mock(SysTenantRepository.class),
            sysTenantUserRepository, mock(SysUserPositionRepository.class), sysUserRepository,
            sysIdentityService, mock(SysImpersonationSessionService.class), sysLoginSessionService,
            mock(SysMenuService.class), mock(SysOAuthLoginService.class), sysSettingValueService,
            mock(SysTenantService.class), mock(SysUserDeptService.class),
            mock(SysUserOrgService.class), mock(SysUserPreferenceService.class), sysVerifyCodeService,
            mock(ApplicationEventPublisher.class), passwordEncoder, behaviorCaptchaManager,
            captchaPassTokenManager, loginLockManager, oauthBindTokenManager, powChallengeManager,
            mock(PreAuthTokenManager.class), refreshTokenManager, mock(SessionContextCache.class),
            mock(UserContextCache.class),
            loginLogRecorder, new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());
    }

    @Test
    void lockedSubjectIsRejectedBeforePasswordCheck() {
        when(loginLockManager.getLockRemainingSeconds(SUBJECT)).thenReturn(61L);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals("auth.login.locked", ex.getMessageKey());
        assertArrayEquals(new Object[]{2L}, ex.getMessageArgs());
        verify(sysIdentityRepository, never()).findVerifiedByTypeAndIdentifier(any(), anyString());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
        verify(powChallengeManager, never()).verify(any());
    }

    @Test
    void invalidPowIsRejectedBeforePasswordCheckWithoutCounting() {
        when(powChallengeManager.verify(POW_PAYLOAD)).thenReturn(false);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals("auth.captcha.pow.invalid", ex.getMessageKey());
        verify(sysIdentityRepository, never()).findVerifiedByTypeAndIdentifier(any(), anyString());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
    }

    @Test
    void disabledCaptchaSkipsPowCheck() {
        when(sysSettingValueService.getPlatformLoginCaptchaSetting()).thenReturn(disabledCaptchaSetting());
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setPowPayload(null);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verify(powChallengeManager, never()).verify(any());
        verify(loginLockManager, never()).getFailureCount(any());
        verify(loginLockManager, never()).getIpFailureCount(any());
        verify(captchaPassTokenManager, never()).consume(any(), any());
    }

    @Test
    void belowThresholdSkipsCaptcha() {
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setCaptchaToken(CAPTCHA_TOKEN);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verify(captchaPassTokenManager, never()).consume(any(), any());
        verifyFailureRecorded();
    }

    @Test
    void thresholdReachedRequiresCaptchaBeforePasswordCheck() {
        when(loginLockManager.getFailureCount(SUBJECT)).thenReturn(3L);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.CAPTCHA_REQUIRED.getCode(), ex.getCode());
        verify(captchaPassTokenManager).consume(null, "admin");
        verify(sysIdentityRepository, never()).findVerifiedByTypeAndIdentifier(any(), anyString());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
        verify(loginLockManager, never()).recordIpFailure(any(), any());
    }

    @Test
    void ipThresholdReachedRequiresCaptcha() {
        when(loginLockManager.getIpFailureCount(CLIENT_IP)).thenReturn(10L);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.CAPTCHA_REQUIRED.getCode(), ex.getCode());
        verify(sysIdentityRepository, never()).findVerifiedByTypeAndIdentifier(any(), anyString());
    }

    @Test
    void captchaTokenFromRequestIsConsumedWhenThresholdReached() {
        when(loginLockManager.getFailureCount(SUBJECT)).thenReturn(3L);
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setCaptchaToken(CAPTCHA_TOKEN);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.CAPTCHA_REQUIRED.getCode(), ex.getCode());
        verify(captchaPassTokenManager).consume(CAPTCHA_TOKEN, "admin");
    }

    @Test
    void validCaptchaTokenProceedsToPasswordCheck() {
        when(loginLockManager.getFailureCount(SUBJECT)).thenReturn(3L);
        when(captchaPassTokenManager.consume(CAPTCHA_TOKEN, "admin")).thenReturn(true);
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setCaptchaToken(CAPTCHA_TOKEN);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verifyFailureRecorded();
    }

    @Test
    void powChallengeUsesPlatformSettingAndIsOmittedWhenDisabled() {
        PowChallenge challenge = new PowChallenge(
            new PowChallenge.Parameters("SHA-256", "nonce", "salt", 1, 32, "prefix", "key-sig", 1792396800L), "sig");
        when(powChallengeManager.createChallenge(100000, Duration.ofMinutes(5))).thenReturn(challenge);

        SysPowChallengeVO vo = service.getPowChallenge();

        assertEquals("sig", vo.signature());
        assertEquals("prefix", vo.parameters().keyPrefix());
        assertEquals(1792396800L, vo.parameters().expiresAt());

        when(sysSettingValueService.getPlatformLoginCaptchaSetting()).thenReturn(disabledCaptchaSetting());
        assertNull(service.getPowChallenge());
    }

    @Test
    void desktopBehaviorCaptchaUsesDesktopTypes() {
        when(sysSettingValueService.getPlatformLoginCaptchaSetting()).thenReturn(captchaSetting(
            List.of(LoginCaptchaType.SLIDER), List.of(LoginCaptchaType.WORD_IMAGE_CLICK)));
        BehaviorCaptcha captcha = new BehaviorCaptcha("SLIDER_abc", "SLIDER", "data:bg", "data:tpl", 600, 360, 110, 360, null, null);
        when(behaviorCaptchaManager.generate("SLIDER")).thenReturn(captcha);

        SysBehaviorCaptchaVO vo = service.getBehaviorCaptcha(false);

        assertEquals("SLIDER_abc", vo.id());
        assertEquals("data:tpl", vo.templateImage());
        assertEquals(600, vo.backgroundImageWidth());
        assertNull(vo.clickCount());
    }

    @Test
    void mobileBehaviorCaptchaUsesMobileTypes() {
        BehaviorCaptcha captcha = new BehaviorCaptcha("WORD_IMAGE_CLICK_abc", "WORD_IMAGE_CLICK", "data:bg", "data:tip",
            600, 360, 286, 76, null, 4);
        when(behaviorCaptchaManager.generate("WORD_IMAGE_CLICK")).thenReturn(captcha);

        SysBehaviorCaptchaVO vo = service.getBehaviorCaptcha(true);

        assertEquals("WORD_IMAGE_CLICK", vo.type());
        assertEquals(4, vo.clickCount());
    }

    @Test
    void disabledCaptchaRejectsBehaviorCaptchaWithoutGenerating() {
        when(sysSettingValueService.getPlatformLoginCaptchaSetting()).thenReturn(disabledCaptchaSetting());

        BizException ex = assertThrows(BizException.class, () -> service.getBehaviorCaptcha(false));

        assertEquals("auth.captcha.disabled", ex.getMessageKey());
        verify(behaviorCaptchaManager, never()).generate(any());
    }

    @Test
    void passedBehaviorCaptchaIssuesTokenBoundToAccount() {
        when(behaviorCaptchaManager.verify(eq("SLIDER_abc"), any())).thenReturn(BehaviorCaptchaVerifyResult.PASSED);
        when(captchaPassTokenManager.issue("admin", Duration.ofMinutes(2))).thenReturn(CAPTCHA_TOKEN);

        SysCaptchaPassVO vo = service.verifyBehaviorCaptcha(behaviorVerifyDTO());

        assertEquals(CAPTCHA_TOKEN, vo.captchaToken());
        verify(behaviorCaptchaManager).verify(eq("SLIDER_abc"), argThat((BehaviorCaptchaTrack track) ->
            track.bgImageWidth() == 300 && track.points().size() == 2 && "UP".equals(track.points().get(1).type())));
    }

    @Test
    void failedOrExpiredBehaviorCaptchaDoesNotIssueToken() {
        when(behaviorCaptchaManager.verify(eq("SLIDER_abc"), any())).thenReturn(BehaviorCaptchaVerifyResult.FAILED);
        BizException failed = assertThrows(BizException.class, () -> service.verifyBehaviorCaptcha(behaviorVerifyDTO()));
        assertEquals("auth.captcha.behavior.failed", failed.getMessageKey());

        when(behaviorCaptchaManager.verify(eq("SLIDER_abc"), any())).thenReturn(BehaviorCaptchaVerifyResult.EXPIRED);
        BizException expired = assertThrows(BizException.class, () -> service.verifyBehaviorCaptcha(behaviorVerifyDTO()));
        assertEquals("auth.captcha.behavior.expired", expired.getMessageKey());

        verify(captchaPassTokenManager, never()).issue(any(), any());
    }

    @Test
    void wrongPasswordCountsFailure() {
        stubIdentity();
        when(passwordEncoder.matches("wrong", "hash")).thenReturn(false);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("wrong")));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verifyFailureRecorded();
        verify(loginLockManager).recordIpFailure(CLIENT_IP, Duration.ofMinutes(15));
        verify(loginLockManager, never()).clearFailures(any());
    }

    @Test
    void unknownAccountCountsFailureWithSameSubject() {
        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verifyFailureRecorded();
    }

    @Test
    void failureReachingThresholdReportsLock() {
        when(loginLockManager.recordFailure(eq(SUBJECT), any(), anyInt(), any(), any())).thenReturn(new FailureStatus(0, 900L));

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals("auth.login.locked", ex.getMessageKey());
        assertArrayEquals(new Object[]{15L}, ex.getMessageArgs());
    }

    @Test
    void longLockIsReportedInHours() {
        when(loginLockManager.recordFailure(eq(SUBJECT), any(), anyInt(), any(), any())).thenReturn(new FailureStatus(0, 5400L));

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals("auth.login.locked-hours", ex.getMessageKey());
        assertArrayEquals(new Object[]{2L}, ex.getMessageArgs());
    }

    @Test
    void failureFarFromNextLockKeepsPlainMessage() {
        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        assertNull(ex.getMessageKey());
    }

    @Test
    void failureNearNextLockWarnsRemainingAttempts() {
        when(loginLockManager.recordFailure(eq(SUBJECT), any(), anyInt(), any(), any())).thenReturn(new FailureStatus(2, 1800L));

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        assertEquals("auth.login.failed.lock-warning", ex.getMessageKey());
        assertArrayEquals(new Object[]{2, 30L}, ex.getMessageArgs());
    }

    @Test
    void failureNearLongLockWarnsInHours() {
        when(loginLockManager.recordFailure(eq(SUBJECT), any(), anyInt(), any(), any())).thenReturn(new FailureStatus(1, 7200L));

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        assertEquals("auth.login.failed.lock-warning-hours", ex.getMessageKey());
        assertArrayEquals(new Object[]{1, 2L}, ex.getMessageArgs());
    }

    @Test
    void correctPasswordClearsFailuresEvenWhenAccountDisabled() {
        stubIdentity();
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.DISABLED.getCode());
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals(ResultCode.ACCOUNT_DISABLED.getCode(), ex.getCode());
        verify(loginLockManager).clearFailures(SUBJECT);
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
        verify(loginLockManager, never()).recordIpFailure(any(), any());
    }

    @Test
    void correctPasswordStillRejectedWhenLockLandsDuringCheck() {
        // 同一登录标识若在密码校验期间被锁定，密码正确也应拒绝登录
        stubIdentity();
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        when(loginLockManager.getLockRemainingSeconds(SUBJECT)).thenReturn(0L, 300L);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO("secret")));

        assertEquals("auth.login.locked", ex.getMessageKey());
        verify(loginLockManager, never()).clearFailures(any());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
        verify(sysUserRepository, never()).findById(any());
    }

    @Test
    void expiredBindTokenIsRejectedBeforePasswordCheck() {
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setBindToken("bind-token");

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals("auth.oauth.bind-token.expired", ex.getMessageKey());
        verify(passwordEncoder, never()).matches(any(), any());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
    }

    @Test
    void wrongPasswordKeepsBindTokenForRetry() {
        when(oauthBindTokenManager.exists("bind-token")).thenReturn(true);
        stubIdentity();
        SysAuthLoginDTO loginDTO = loginDTO("wrong");
        loginDTO.setBindToken("bind-token");

        assertThrows(BizException.class, () -> service.login(loginDTO));

        verify(oauthBindTokenManager, never()).consume(any());
        verify(sysIdentityService, never()).bindOAuth(any(), any(), any(), any(), any());
    }

    @Test
    void passedCredentialBindsPendingOAuthAccount() {
        when(oauthBindTokenManager.exists("bind-token")).thenReturn(true);
        when(oauthBindTokenManager.consume("bind-token")).thenReturn(Optional.of(
            new OAuthBindTokenManager.PendingBinding("feishu", "on_union", "张三", Map.of("openId", "ou_1"))));
        stubIdentity();
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.ENABLED.getCode());
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setBindToken("bind-token");

        // 测试用户没有可进入的租户，绑定在进入工作区之前完成，登录随后因无租户被拒绝
        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.NO_TENANT_ACCESS.getCode(), ex.getCode());
        verify(sysIdentityService).bindOAuth(USER_ID, IdentityType.FEISHU, "on_union", "张三", Map.of("openId", "ou_1"));
    }

    @Test
    void accountLoginWithoutPasswordIsRejectedWithoutCounting() {
        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO(null)));

        assertEquals(ResultCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("auth.login.password.required", ex.getMessageKey());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
    }

    @Test
    void codeLoginIsRejectedWhenMethodDisabled() {
        BizException ex = assertThrows(BizException.class, () -> service.login(codeLoginDTO()));

        assertEquals("auth.login.identity-type.disabled", ex.getMessageKey());
        verify(sysVerifyCodeService, never()).verify(any(), any(), any(), any(), any());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
    }

    @Test
    void codeLoginWithoutCodeIsRejectedWithoutCounting() {
        enableCodeLogin();
        SysAuthLoginDTO loginDTO = codeLoginDTO();
        loginDTO.setCode(null);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.PARAM_INVALID.getCode(), ex.getCode());
        assertEquals("auth.login.code.required", ex.getMessageKey());
        verify(sysVerifyCodeService, never()).verify(any(), any(), any(), any(), any());
        verify(loginLockManager, never()).recordFailure(any(), any(), anyInt(), any(), any());
    }

    @Test
    void wrongLoginCodeCountsFailureUnderAddressSubject() {
        enableCodeLogin();
        when(sysVerifyCodeService.verify(VerifyCodePurpose.LOGIN, IdentityType.EMAIL, "user@example.com", null, "382917"))
            .thenReturn(VerifyCodeManager.CheckResult.MISMATCH);

        BizException ex = assertThrows(BizException.class, () -> service.login(codeLoginDTO()));

        assertEquals(ResultCode.CAPTCHA_INVALID.getCode(), ex.getCode());
        assertEquals("auth.verify-code.mismatch", ex.getMessageKey());
        verify(loginLockManager).recordFailure(eq(EMAIL_SUBJECT), any(), anyInt(), any(), any());
        verify(sysIdentityRepository, never()).findVerifiedByTypeAndIdentifier(any(), anyString());
    }

    @Test
    void wrongLoginCodeNearLockWarnsWithCodeMessage() {
        enableCodeLogin();
        when(sysVerifyCodeService.verify(any(), any(), any(), any(), any())).thenReturn(VerifyCodeManager.CheckResult.MISMATCH);
        when(loginLockManager.recordFailure(eq(EMAIL_SUBJECT), any(), anyInt(), any(), any())).thenReturn(new FailureStatus(2, 1800L));

        BizException ex = assertThrows(BizException.class, () -> service.login(codeLoginDTO()));

        assertEquals(ResultCode.CAPTCHA_INVALID.getCode(), ex.getCode());
        assertEquals("auth.login.code-failed.lock-warning", ex.getMessageKey());
        assertArrayEquals(new Object[]{2, 30L}, ex.getMessageArgs());
    }

    @Test
    void passedCodeWithoutBoundIdentityLooksLikeWrongCode() {
        enableCodeLogin();
        when(sysVerifyCodeService.verify(any(), any(), any(), any(), any())).thenReturn(VerifyCodeManager.CheckResult.PASSED);

        BizException ex = assertThrows(BizException.class, () -> service.login(codeLoginDTO()));

        assertEquals("auth.verify-code.mismatch", ex.getMessageKey());
        verify(loginLockManager).recordFailure(eq(EMAIL_SUBJECT), any(), anyInt(), any(), any());
    }

    @Test
    void passedCodeClearsFailuresOfBoundEmail() {
        enableCodeLogin();
        when(sysVerifyCodeService.verify(any(), any(), any(), any(), any())).thenReturn(VerifyCodeManager.CheckResult.PASSED);
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(identity.getUserId()).thenReturn(USER_ID);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.EMAIL, "user@example.com"))
            .thenReturn(identity);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.DISABLED.getCode());
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);

        BizException ex = assertThrows(BizException.class, () -> service.login(codeLoginDTO()));

        assertEquals(ResultCode.ACCOUNT_DISABLED.getCode(), ex.getCode());
        verify(loginLockManager).clearFailures(EMAIL_SUBJECT);
        verify(passwordEncoder, never()).matches(any(), any());
    }

    @Test
    void loginCodeIsIssuedWithoutDeliveryForUnknownAddress() {
        enableCodeLogin();

        service.sendLoginCode(codeSendDTO(IdentityType.EMAIL, " User@Example.com "));

        verify(sysVerifyCodeService).sendLoginCode(IdentityType.EMAIL, "user@example.com", false);
    }

    @Test
    void loginCodeIsDeliveredToBoundPhone() {
        enableCodeLogin();
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.PHONE, "+8613800138000"))
            .thenReturn(identity);

        service.sendLoginCode(codeSendDTO(IdentityType.PHONE, "138 0013 8000"));

        verify(sysVerifyCodeService).sendLoginCode(IdentityType.PHONE, "+8613800138000", true);
    }

    @Test
    void lockedAddressGetsNoLoginCode() {
        enableCodeLogin();
        when(loginLockManager.getLockRemainingSeconds(EMAIL_SUBJECT)).thenReturn(61L);

        BizException ex = assertThrows(BizException.class,
            () -> service.sendLoginCode(codeSendDTO(IdentityType.EMAIL, "user@example.com")));

        assertEquals("auth.login.locked", ex.getMessageKey());
        verify(sysVerifyCodeService, never()).sendLoginCode(any(), any(), anyBoolean());
    }

    @Test
    void invalidPowSendsNoLoginCode() {
        enableCodeLogin();
        SysAuthLoginCodeSendDTO sendDTO = codeSendDTO(IdentityType.EMAIL, "user@example.com");
        sendDTO.setPowPayload("stale-payload");

        BizException ex = assertThrows(BizException.class, () -> service.sendLoginCode(sendDTO));

        assertEquals("auth.captcha.pow.invalid", ex.getMessageKey());
        verify(sysVerifyCodeService, never()).sendLoginCode(any(), any(), anyBoolean());
    }

    @Test
    void disabledMethodSendsNoLoginCode() {
        BizException ex = assertThrows(BizException.class,
            () -> service.sendLoginCode(codeSendDTO(IdentityType.EMAIL, "user@example.com")));

        assertEquals("auth.login.identity-type.disabled", ex.getMessageKey());
        verify(sysVerifyCodeService, never()).sendLoginCode(any(), any(), anyBoolean());
    }

    @Test
    void blockedIpIsRejectedBeforeAnyLoginStep() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.7");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        when(sysSettingValueService.getPlatformIpBlockSetting())
            .thenReturn(new IpBlockSetting(List.of(new IpBlockSetting.Rule("203.0.113.0/24", "批量发送验证码"))));
        try {
            List<BizException> rejections = List.of(
                assertThrows(BizException.class, () -> service.login(loginDTO("secret"))),
                assertThrows(BizException.class, () -> service.sendLoginCode(codeSendDTO(IdentityType.EMAIL, "user@example.com"))),
                assertThrows(BizException.class, () -> service.getBehaviorCaptcha(false)),
                assertThrows(BizException.class, () -> service.verifyBehaviorCaptcha(behaviorVerifyDTO())));

            for (BizException ex : rejections) {
                assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
                assertEquals("auth.login.ip-blocked", ex.getMessageKey());
            }
            verify(loginLockManager, never()).getLockRemainingSeconds(any());
            verify(passwordEncoder, never()).matches(any(), any());
            verify(sysVerifyCodeService, never()).sendLoginCode(any(), any(), anyBoolean());
            verify(behaviorCaptchaManager, never()).generate(any());
            verify(behaviorCaptchaManager, never()).verify(any(), any());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void loginCodeOutsideAllowlistSkipsDeliveryWithoutThrowingToPreventEnumeration() {
        enableCodeLogin();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.8");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            SysIdentity identity = mock(SysIdentity.class);
            when(identity.isEnabled()).thenReturn(true);
            when(identity.getUserId()).thenReturn(USER_ID);
            when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.EMAIL, "user@example.com"))
                .thenReturn(identity);
            when(sysRoleRepository.existsEnabledPlatformRoleByUserId(USER_ID)).thenReturn(true);
            when(sysSettingValueService.getWorkspaceIpAllowSetting(null))
                .thenReturn(new IpAllowSetting(true, IpAllowScope.LOGIN_ONLY,
                    List.of(new IpBlockSetting.Rule("198.51.100.0/24", "仅办公网"))));

            service.sendLoginCode(codeSendDTO(IdentityType.EMAIL, "user@example.com"));

            verify(sysVerifyCodeService).sendLoginCode(IdentityType.EMAIL, "user@example.com", false);
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void blockedIpTakesPrecedenceOverWorkspaceAllowlistOnRefreshToken() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRemoteAddr("203.0.113.9");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        try {
            when(sysSettingValueService.getPlatformIpBlockSetting())
                .thenReturn(new IpBlockSetting(List.of(new IpBlockSetting.Rule("203.0.113.0/24", "黑名单"))));
            when(sysSettingValueService.getWorkspaceIpAllowSetting(10L))
                .thenReturn(new IpAllowSetting(true, IpAllowScope.LOGIN_ONLY,
                    List.of(new IpBlockSetting.Rule("198.51.100.0/24", "白名单"))));

            SysUser user = new SysUser();
            user.setId(USER_ID);
            user.setStatus(CommonStatus.ENABLED.getCode());
            SysTenantUser membership = SysTenantUser.builder().id(11L).tenantId(10L)
                .status(CommonStatus.ENABLED.getCode()).build();
            SysLoginSession session = mock(SysLoginSession.class);
            when(session.isActive()).thenReturn(true);
            when(session.getUserId()).thenReturn(USER_ID);
            when(session.getTenantId()).thenReturn(10L);
            when(session.getLoginDevice()).thenReturn(LoginDevice.WEB.name());
            when(refreshTokenManager.validate("refresh-1"))
                .thenReturn(Optional.of(new RefreshTokenManager.RefreshRecord(USER_ID, 10L, LoginDevice.WEB.name())));
            when(sysLoginSessionService.getActiveByRefreshToken("refresh-1")).thenReturn(session);
            when(sysUserRepository.findById(USER_ID)).thenReturn(user);
            when(sysTenantUserRepository.findByTenantIdAndUserId(10L, USER_ID)).thenReturn(membership);

            SysAuthRefreshDTO dto = new SysAuthRefreshDTO();
            dto.setRefreshToken("refresh-1");
            BizException ex = assertThrows(BizException.class, () -> service.refreshToken(dto));

            assertEquals(ResultCode.FORBIDDEN.getCode(), ex.getCode());
            assertEquals("auth.login.ip-blocked", ex.getMessageKey());
            verify(sysSettingValueService, never()).getWorkspaceIpAllowSetting(any());
        } finally {
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void accountLoginStripsLeadingAndTrailingSpaces() {
        stubIdentity();
        when(passwordEncoder.matches("secret", "hash")).thenReturn(true);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("admin");
        user.setStatus(CommonStatus.DISABLED.getCode());
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);

        SysAuthLoginDTO loginDTO = loginDTO("  secret  ");
        loginDTO.setAccount("  admin  ");

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.ACCOUNT_DISABLED.getCode(), ex.getCode());
        verify(sysIdentityRepository).findVerifiedByTypeAndIdentifier(IdentityType.ACCOUNT, "admin");
        verify(passwordEncoder).matches("secret", "hash");
        verify(loginLockManager).clearFailures(SUBJECT);
        verify(loginLogRecorder).loginRejected(null, "admin", String.valueOf(ResultCode.ACCOUNT_DISABLED.getCode()), null);
    }

    @Test
    void behaviorCaptchaIssueAndConsumeStripAccountSpaces() {
        when(behaviorCaptchaManager.verify(eq("SLIDER_abc"), any())).thenReturn(BehaviorCaptchaVerifyResult.PASSED);
        when(captchaPassTokenManager.issue("admin", Duration.ofMinutes(2))).thenReturn(CAPTCHA_TOKEN);

        SysAuthBehaviorCaptchaVerifyDTO verifyDTO = behaviorVerifyDTO();
        verifyDTO.setAccount("  admin  ");
        SysCaptchaPassVO vo = service.verifyBehaviorCaptcha(verifyDTO);

        assertEquals(CAPTCHA_TOKEN, vo.captchaToken());
        verify(captchaPassTokenManager).issue("admin", Duration.ofMinutes(2));

        when(loginLockManager.getFailureCount(SUBJECT)).thenReturn(3L);
        when(captchaPassTokenManager.consume(CAPTCHA_TOKEN, "admin")).thenReturn(true);
        SysAuthLoginDTO loginDTO = loginDTO("secret");
        loginDTO.setAccount("  admin  ");
        loginDTO.setCaptchaToken(CAPTCHA_TOKEN);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verify(captchaPassTokenManager).consume(CAPTCHA_TOKEN, "admin");
        verifyFailureRecorded();
    }

    @Test
    void phoneCodeLoginStripsPhoneAndCodeSpaces() {
        enableCodeLogin();
        when(sysVerifyCodeService.verify(VerifyCodePurpose.LOGIN, IdentityType.PHONE, "+8613800138000", null, "382917"))
            .thenReturn(VerifyCodeManager.CheckResult.PASSED);
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(identity.getUserId()).thenReturn(USER_ID);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.PHONE, "+8613800138000"))
            .thenReturn(identity);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("phoneUser");
        user.setStatus(CommonStatus.DISABLED.getCode());
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);

        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setIdentityType(IdentityType.PHONE);
        loginDTO.setAccount(" 13800138000 ");
        loginDTO.setCode(" 382917 ");
        loginDTO.setPowPayload(POW_PAYLOAD);

        BizException ex = assertThrows(BizException.class, () -> service.login(loginDTO));

        assertEquals(ResultCode.ACCOUNT_DISABLED.getCode(), ex.getCode());
        verify(sysVerifyCodeService).verify(VerifyCodePurpose.LOGIN, IdentityType.PHONE, "+8613800138000", null, "382917");
        verify(loginLockManager).clearFailures("PHONE:+8613800138000");
        verify(loginLogRecorder).loginRejected(null, "+8613800138000",
            String.valueOf(ResultCode.ACCOUNT_DISABLED.getCode()), null);
    }

    /**
     * 开启邮箱和短信验证码登录；失败次数默认为 0，邮箱地址的登录不需要行为验证码
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private void enableCodeLogin() {
        when(sysSettingValueService.getPlatformLoginIdentitySetting()).thenReturn(new LoginIdentitySetting(true, true, true,
            OAuthLoginSetting.defaultSetting(), OAuthLoginSetting.defaultSetting(), OAuthLoginSetting.defaultSetting(), null, true));
    }

    /**
     * 断言按默认锁定策略记录了一次失败：连续失败次数保留 1 天，每 5 次锁定一次，首次 15 分钟，最长 1 天
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-15
     */
    private void verifyFailureRecorded() {
        verify(loginLockManager).recordFailure(SUBJECT, Duration.ofDays(1), 5, Duration.ofMinutes(15), Duration.ofDays(1));
    }

    private void stubIdentity() {
        SysIdentity identity = mock(SysIdentity.class);
        when(identity.isEnabled()).thenReturn(true);
        when(identity.getCredential()).thenReturn("hash");
        when(identity.getUserId()).thenReturn(USER_ID);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.ACCOUNT, "admin")).thenReturn(identity);
    }

    private static LoginCaptchaSetting captchaSetting(List<LoginCaptchaType> desktopTypes, List<LoginCaptchaType> mobileTypes) {
        return new LoginCaptchaSetting(true, 100000, 5, 3, 10, 15, desktopTypes, mobileTypes, 2);
    }

    private static LoginCaptchaSetting disabledCaptchaSetting() {
        return new LoginCaptchaSetting(false, 100000, 5, 3, 10, 15, List.of(LoginCaptchaType.SLIDER),
            List.of(LoginCaptchaType.WORD_IMAGE_CLICK), 2);
    }

    private static SysAuthBehaviorCaptchaVerifyDTO behaviorVerifyDTO() {
        SysAuthBehaviorCaptchaVerifyDTO.Track track = new SysAuthBehaviorCaptchaVerifyDTO.Track();
        track.setBgImageWidth(300);
        track.setBgImageHeight(180);
        track.setStartTime(1000L);
        track.setStopTime(2000L);
        track.setTrackList(List.of(trackPoint(0f, "DOWN"), trackPoint(120f, "UP")));
        SysAuthBehaviorCaptchaVerifyDTO verifyDTO = new SysAuthBehaviorCaptchaVerifyDTO();
        verifyDTO.setId("SLIDER_abc");
        verifyDTO.setAccount("admin");
        verifyDTO.setTrack(track);
        return verifyDTO;
    }

    private static SysAuthBehaviorCaptchaVerifyDTO.TrackPoint trackPoint(float x, String type) {
        SysAuthBehaviorCaptchaVerifyDTO.TrackPoint point = new SysAuthBehaviorCaptchaVerifyDTO.TrackPoint();
        point.setX(x);
        point.setY(0f);
        point.setT(x);
        point.setType(type);
        return point;
    }

    private static SysAuthLoginDTO codeLoginDTO() {
        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setIdentityType(IdentityType.EMAIL);
        loginDTO.setAccount("User@Example.com");
        loginDTO.setCode("382917");
        loginDTO.setPowPayload(POW_PAYLOAD);
        return loginDTO;
    }

    private static SysAuthLoginCodeSendDTO codeSendDTO(IdentityType identityType, String target) {
        SysAuthLoginCodeSendDTO sendDTO = new SysAuthLoginCodeSendDTO();
        sendDTO.setIdentityType(identityType);
        sendDTO.setTarget(target);
        sendDTO.setPowPayload(POW_PAYLOAD);
        return sendDTO;
    }

    private static SysAuthLoginDTO loginDTO(String password) {
        SysAuthLoginDTO loginDTO = new SysAuthLoginDTO();
        loginDTO.setAccount("admin");
        loginDTO.setPassword(password);
        loginDTO.setPowPayload(POW_PAYLOAD);
        return loginDTO;
    }
}
