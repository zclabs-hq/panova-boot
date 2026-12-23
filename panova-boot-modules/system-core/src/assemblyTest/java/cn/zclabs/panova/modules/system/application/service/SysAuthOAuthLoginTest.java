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
import cn.zclabs.panova.infrastructure.security.captcha.BehaviorCaptchaManager;
import cn.zclabs.panova.infrastructure.security.captcha.PowChallengeManager;
import cn.zclabs.panova.infrastructure.security.login.LoginLockManager;
import cn.zclabs.panova.infrastructure.security.session.SessionContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.token.CaptchaPassTokenManager;
import cn.zclabs.panova.infrastructure.security.token.OAuthBindTokenManager;
import cn.zclabs.panova.infrastructure.security.token.PreAuthTokenManager;
import cn.zclabs.panova.infrastructure.security.token.RefreshTokenManager;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.assembler.SysAuthCaptchaAssemblerImpl;
import cn.zclabs.panova.modules.system.application.assembler.SysIdentityAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.auth.SysAuthOAuthLoginDTO;
import cn.zclabs.panova.modules.system.controller.vo.auth.SysAuthTokenVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysRoleRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysTenantUserRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserPositionRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.setting.IpBlockSetting;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 扫码登录：未绑定时签发待绑定令牌，已绑定时校验身份和用户状态，失败时记录登录拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
class SysAuthOAuthLoginTest {

    /**
     * 测试用户 ID
     */
    private static final Long USER_ID = 3L;

    /**
     * 规范化后的飞书 union_id
     */
    private static final String SUBJECT = "on_union";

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
     * 扫码平台配置与授权码换取
     */
    private SysOAuthLoginService sysOAuthLoginService;

    /**
     * 待绑定令牌
     */
    private OAuthBindTokenManager oauthBindTokenManager;

    /**
     * 登录日志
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
        sysOAuthLoginService = mock(SysOAuthLoginService.class);
        oauthBindTokenManager = mock(OAuthBindTokenManager.class);
        loginLogRecorder = mock(LoginLogRecorder.class);
        SysSettingValueService sysSettingValueService = mock(SysSettingValueService.class);
        when(sysSettingValueService.getPlatformIpBlockSetting()).thenReturn(IpBlockSetting.defaultSetting());
        service = new SysAuthService(sysIdentityRepository, mock(SysRoleRepository.class),
            mock(SysTenantRepository.class),
            mock(SysTenantUserRepository.class), mock(SysUserPositionRepository.class), sysUserRepository,
            sysIdentityService, mock(SysImpersonationSessionService.class), mock(SysLoginSessionService.class),
            mock(SysMenuService.class), sysOAuthLoginService, sysSettingValueService,
            mock(SysTenantService.class), mock(SysUserDeptService.class),
            mock(SysUserOrgService.class), mock(SysUserPreferenceService.class), mock(SysVerifyCodeService.class),
            mock(ApplicationEventPublisher.class), mock(PasswordEncoder.class), mock(BehaviorCaptchaManager.class),
            mock(CaptchaPassTokenManager.class), mock(LoginLockManager.class), oauthBindTokenManager,
            mock(PowChallengeManager.class), mock(PreAuthTokenManager.class), mock(RefreshTokenManager.class),
            mock(SessionContextCache.class), mock(UserContextCache.class), loginLogRecorder,
            new SysAuthCaptchaAssemblerImpl(), new SysIdentityAssemblerImpl());
        when(sysOAuthLoginService.exchangeLogin(IdentityType.FEISHU, "code", "state", "WEB"))
            .thenReturn(new OAuthUserProfileDTO(SUBJECT, "张三", Map.of("openId", "ou_1")));
    }

    @Test
    void unboundAccountReturnsBindToken() {
        when(oauthBindTokenManager.issue(any())).thenReturn("bind-token");

        SysAuthTokenVO token = service.oauthLogin(IdentityType.FEISHU, loginDTO());

        // 只返回待绑定信息，不签发访问令牌
        assertTrue(token.isRequireBinding());
        assertEquals("bind-token", token.getBindToken());
        assertEquals(IdentityType.FEISHU, token.getBindIdentityType());
        assertEquals("张三", token.getBindDisplayName());
        assertNull(token.getAccessToken());
        ArgumentCaptor<OAuthBindTokenManager.PendingBinding> binding =
            ArgumentCaptor.forClass(OAuthBindTokenManager.PendingBinding.class);
        verify(oauthBindTokenManager).issue(binding.capture());
        assertEquals(new OAuthBindTokenManager.PendingBinding("feishu", SUBJECT, "张三", Map.of("openId", "ou_1")),
            binding.getValue());
    }

    @Test
    void disabledIdentityIsRejectedAsLoginFailure() {
        SysIdentity identity = identity(CommonStatus.DISABLED);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.FEISHU, SUBJECT)).thenReturn(identity);

        BizException ex = assertThrows(BizException.class, () -> service.oauthLogin(IdentityType.FEISHU, loginDTO()));

        assertEquals(ResultCode.LOGIN_FAILED.getCode(), ex.getCode());
        verify(sysUserRepository, never()).findById(any());
        verify(oauthBindTokenManager, never()).issue(any());
    }

    @Test
    void disabledUserIsRejectedAndRecordedWithAccount() {
        SysIdentity identity = identity(CommonStatus.ENABLED);
        when(sysIdentityRepository.findVerifiedByTypeAndIdentifier(IdentityType.FEISHU, SUBJECT)).thenReturn(identity);
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("zhangsan");
        user.setStatus(CommonStatus.DISABLED.getCode());
        when(sysUserRepository.findById(USER_ID)).thenReturn(user);

        BizException ex = assertThrows(BizException.class, () -> service.oauthLogin(IdentityType.FEISHU, loginDTO()));

        assertEquals(ResultCode.ACCOUNT_DISABLED.getCode(), ex.getCode());
        verify(loginLogRecorder).loginRejected(USER_ID, "zhangsan", String.valueOf(ex.getCode()), "WEB");
    }

    @Test
    void exchangeFailureIsRecordedWithoutUser() {
        when(sysOAuthLoginService.exchangeLogin(IdentityType.FEISHU, "code", "state", "WEB"))
            .thenThrow(BizException.i18n("auth.oauth.state.invalid"));

        BizException ex = assertThrows(BizException.class, () -> service.oauthLogin(IdentityType.FEISHU, loginDTO()));

        assertEquals("auth.oauth.state.invalid", ex.getMessageKey());
        verify(loginLogRecorder).loginRejected(isNull(), isNull(), eq(String.valueOf(ex.getCode())), eq("WEB"));
        verify(sysIdentityRepository, never()).findVerifiedByTypeAndIdentifier(any(), any());
    }

    private static SysIdentity identity(CommonStatus status) {
        return SysIdentity.builder().userId(USER_ID).identityType(IdentityType.FEISHU).identifier(SUBJECT)
            .verifiedFlag(1).status(status.getCode()).build();
    }

    private static SysAuthOAuthLoginDTO loginDTO() {
        SysAuthOAuthLoginDTO loginDTO = new SysAuthOAuthLoginDTO();
        loginDTO.setCode("code");
        loginDTO.setState("state");
        loginDTO.setLoginDevice("WEB");
        return loginDTO;
    }
}
