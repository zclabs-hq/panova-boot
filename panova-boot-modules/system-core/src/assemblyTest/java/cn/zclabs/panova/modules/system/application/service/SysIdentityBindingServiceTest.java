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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.token.StepUpTokenManager;
import cn.zclabs.panova.infrastructure.security.verifycode.VerifyCodePurpose;
import cn.zclabs.panova.modules.system.api.enums.IdentityStatus;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityBindDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityCodeSendDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityOAuthAuthorizeDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityOAuthBindDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityStepUpDTO;
import cn.zclabs.panova.modules.system.application.dto.identity.SysIdentityUnbindDTO;
import cn.zclabs.panova.modules.system.application.guard.TenantMemberGuard;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysIdentityStatusVO;
import cn.zclabs.panova.modules.system.controller.vo.identity.SysStepUpVO;
import cn.zclabs.panova.modules.system.controller.vo.oauth.SysOAuthAuthorizeVO;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.domain.entity.SysLoginSession;
import cn.zclabs.panova.modules.system.domain.entity.SysUser;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 邮箱、手机号和扫码平台账号的验证身份、绑定、换绑和解绑流程，以及各登录方式的状态推导
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
@ExtendWith(MockitoExtension.class)
class SysIdentityBindingServiceTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    /**
     * 当前用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 当前登录会话 ID
     */
    private static final Long SESSION_ID = 99L;

    /**
     * 有效的身份验证令牌
     */
    private static final String STEP_UP_TOKEN = "step-up-token";

    @Mock
    private SysIdentityService sysIdentityService;

    @Mock
    private SysIdentityRepository sysIdentityRepository;

    @Mock
    private SysUserService sysUserService;

    @Mock
    private SysUserRepository sysUserRepository;

    @Mock
    private SysLoginSessionService sysLoginSessionService;

    @Mock
    private SysVerifyCodeService sysVerifyCodeService;

    @Mock
    private SysMessageService sysMessageService;

    @Mock
    private StepUpTokenManager stepUpTokenManager;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private TenantMemberGuard tenantMemberGuard;

    @Mock
    private SysOAuthLoginService sysOAuthLoginService;

    @InjectMocks
    private SysIdentityBindingService sysIdentityBindingService;

    @BeforeEach
    void setUp() {
        org.springframework.context.support.ResourceBundleMessageSource messages =
            new org.springframework.context.support.ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        new I18nUtils(messages);
        UserContextHolder.set(new UserContext(USER_ID, "zhangsan", "张三", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void rebindWritesIdentityAndNotifiesOriginalAddress() {
        givenStepUpPassed();
        SysIdentity previous = identity(USER_ID, IdentityType.EMAIL, "old@example.com");
        SysIdentity bound = identity(USER_ID, IdentityType.EMAIL, "new@example.com");
        when(sysIdentityRepository.findByUserIdAndType(USER_ID, IdentityType.EMAIL)).thenReturn(previous);
        when(sysIdentityService.bindContact(USER_ID, IdentityType.EMAIL, "new@example.com")).thenReturn(bound);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null, null));

        SysIdentityStatusVO status = sysIdentityBindingService.bind(IdentityType.EMAIL,
            bindDTO(" New@Example.com ", "123456"));

        // 新地址统一成小写后校验验证码、写入身份并同步联系方式
        verify(sysVerifyCodeService).check(VerifyCodePurpose.BIND, IdentityType.EMAIL, "new@example.com", USER_ID, "123456");
        verify(sysIdentityService).bindContact(USER_ID, IdentityType.EMAIL, "new@example.com");
        verify(sysUserService).updateVerifiedContact(USER_ID, IdentityType.EMAIL, "new@example.com");
        MessageSendCommandDTO notice = sentNotice();
        assertThat(notice.receivers()).containsExactly(
            new MessageSendCommandDTO.ExtraReceiver(MessageChannel.EMAIL, "old@example.com", null));
        assertThat(notice.variables()).containsEntry("changeType", "REBIND").containsEntry("identityType", "EMAIL");
        assertThat(status.status()).isEqualTo(IdentityStatus.VERIFIED);
        assertThat(status.maskedValue()).isEqualTo("n***@example.com");
    }

    @Test
    void firstBindSendsNoNotice() {
        givenStepUpPassed();
        when(sysIdentityService.bindContact(USER_ID, IdentityType.PHONE, "+8613800138000"))
            .thenReturn(identity(USER_ID, IdentityType.PHONE, "+8613800138000"));
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null, null));

        sysIdentityBindingService.bind(IdentityType.PHONE, bindDTO("138 0013 8000", "123456"));

        verify(sysIdentityService).bindContact(USER_ID, IdentityType.PHONE, "+8613800138000");
        verify(sysMessageService, never()).send(any());
    }

    @Test
    void addressBoundByOtherUserIsRejectedBeforeCodeCheck() {
        givenStepUpPassed();
        when(sysIdentityRepository.findByTypeAndIdentifier(IdentityType.EMAIL, "taken@example.com"))
            .thenReturn(identity(8L, IdentityType.EMAIL, "taken@example.com"));

        assertThatThrownBy(() -> sysIdentityBindingService.bind(IdentityType.EMAIL, bindDTO("taken@example.com", "123456")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.identity.contact.taken"));

        // 地址不可用时不消耗验证码
        verify(sysVerifyCodeService, never()).check(any(), any(), any(), any(), any());
        verify(sysIdentityService, never()).bindContact(anyLong(), any(), any());
    }

    @Test
    void sameAddressIsRejected() {
        givenStepUpPassed();
        when(sysIdentityRepository.findByUserIdAndType(USER_ID, IdentityType.EMAIL))
            .thenReturn(identity(USER_ID, IdentityType.EMAIL, "same@example.com"));
        SysIdentityCodeSendDTO sendDTO = new SysIdentityCodeSendDTO();
        sendDTO.setStepUpToken(STEP_UP_TOKEN);
        sendDTO.setTarget("SAME@example.com");

        assertThatThrownBy(() -> sysIdentityBindingService.sendBindCode(IdentityType.EMAIL, sendDTO))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.identity.contact.unchanged"));
        verify(sysVerifyCodeService, never()).send(any(), any(), any(), any());
    }

    @Test
    void tokenOfAnotherSessionRequiresStepUp() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(session(USER_ID));
        when(stepUpTokenManager.matches(STEP_UP_TOKEN, USER_ID, SESSION_ID)).thenReturn(false);

        assertThatThrownBy(() -> sysIdentityBindingService.bind(IdentityType.EMAIL, bindDTO("new@example.com", "123456")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.STEP_UP_REQUIRED));
        verify(sysIdentityService, never()).bindContact(anyLong(), any(), any());
    }

    @Test
    void unbindClearsContactAndNotifiesOriginalAddress() {
        givenStepUpPassed();
        when(sysIdentityService.unbind(USER_ID, IdentityType.PHONE))
            .thenReturn(identity(USER_ID, IdentityType.PHONE, "+8613800138000"));
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null, "+8613800138000"));
        SysIdentityUnbindDTO unbindDTO = new SysIdentityUnbindDTO();
        unbindDTO.setStepUpToken(STEP_UP_TOKEN);

        sysIdentityBindingService.unbind(IdentityType.PHONE, unbindDTO);

        verify(sysUserService).updateVerifiedContact(USER_ID, IdentityType.PHONE, null);
        MessageSendCommandDTO notice = sentNotice();
        assertThat(notice.receivers()).containsExactly(
            new MessageSendCommandDTO.ExtraReceiver(MessageChannel.SMS, "+8613800138000", null));
        assertThat(notice.variables()).containsEntry("changeType", "UNBIND");
    }

    @Test
    void stepUpWithPasswordIssuesTokenBoundToSession() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(session(USER_ID));
        when(sysIdentityService.getAccountByUserId(USER_ID))
            .thenReturn(SysIdentity.builder().credential("stored-hash").build());
        when(passwordEncoder.matches("secret", "stored-hash")).thenReturn(true);
        when(stepUpTokenManager.issue(USER_ID, SESSION_ID)).thenReturn(STEP_UP_TOKEN);

        SysStepUpVO stepUp = sysIdentityBindingService.stepUp(passwordStepUp("secret"));

        assertThat(stepUp.stepUpToken()).isEqualTo(STEP_UP_TOKEN);
        assertThat(stepUp.expiresInSeconds()).isEqualTo(600L);
    }

    @Test
    void stepUpWithWrongPasswordIssuesNoToken() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(session(USER_ID));
        when(sysIdentityService.getAccountByUserId(USER_ID))
            .thenReturn(SysIdentity.builder().credential("stored-hash").build());
        when(passwordEncoder.matches("wrong", "stored-hash")).thenReturn(false);

        assertThatThrownBy(() -> sysIdentityBindingService.stepUp(passwordStepUp("wrong")))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.step-up.password.incorrect"));
        verify(stepUpTokenManager, never()).issue(anyLong(), anyLong());
    }

    @Test
    void stepUpWithoutLoginSessionIsForbidden() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(null);

        assertThatThrownBy(() -> sysIdentityBindingService.stepUp(passwordStepUp("secret")))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getResultCode()).isEqualTo(ResultCode.FORBIDDEN);
                assertThat(ex.getMessageKey()).isEqualTo("auth.step-up.session-unavailable");
            });
    }

    @Test
    void adminEnteredPhoneIsUnverified() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null, "+8613800138000"));
        when(sysIdentityService.listByUserId(USER_ID))
            .thenReturn(List.of(identity(USER_ID, IdentityType.ACCOUNT, "zhangsan")));

        List<SysIdentityStatusVO> statuses = sysIdentityBindingService.listUserStatuses(USER_ID);

        verify(tenantMemberGuard).assertCurrentTenantMember(USER_ID);
        assertThat(statuses).extracting(SysIdentityStatusVO::identityType)
            .containsExactly(IdentityType.ACCOUNT, IdentityType.EMAIL, IdentityType.PHONE);
        assertThat(statuses).extracting(SysIdentityStatusVO::status)
            .containsExactly(IdentityStatus.VERIFIED, IdentityStatus.UNBOUND, IdentityStatus.UNVERIFIED);
        assertThat(statuses.get(2).maskedValue()).isEqualTo("+86 138****8000");
    }

    @Test
    void oauthAuthorizeRequiresStepUp() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(session(USER_ID));

        assertThatThrownBy(() -> sysIdentityBindingService.authorizeOAuth(IdentityType.FEISHU, oauthAuthorizeDTO()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getResultCode()).isEqualTo(ResultCode.STEP_UP_REQUIRED));
        verify(sysOAuthLoginService, never()).authorizeBind(any(), any(), any(), any());
    }

    @Test
    void oauthAuthorizeBindsStateToCurrentSession() {
        givenStepUpPassed();
        SysOAuthAuthorizeVO authorize = new SysOAuthAuthorizeVO(IdentityType.FEISHU, "state", "https://passport.feishu.cn",
            300L, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB, null, null);
        when(sysOAuthLoginService.authorizeBind(IdentityType.FEISHU, USER_ID, SESSION_ID, null))
            .thenReturn(authorize);

        assertThat(sysIdentityBindingService.authorizeOAuth(IdentityType.FEISHU, oauthAuthorizeDTO())).isSameAs(authorize);
    }

    @Test
    void oauthBindExchangesWithSessionBoundStateAndWritesIdentity() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(session(USER_ID));
        when(sysOAuthLoginService.exchangeBind(IdentityType.FEISHU, "code", "state", USER_ID, SESSION_ID)).thenReturn(new OAuthUserProfileDTO("on_union", "张三", Map.of("openId", "ou_1")));
        SysIdentity bound = identity(USER_ID, IdentityType.FEISHU, "on_union");
        bound.setDisplayName("张三");
        when(sysIdentityService.bindOAuth(USER_ID, IdentityType.FEISHU, "on_union", "张三", Map.of("openId", "ou_1")))
            .thenReturn(bound);
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null, null));

        SysIdentityStatusVO status = sysIdentityBindingService.bindOAuth(IdentityType.FEISHU, oauthBindDTO());

        // 回调提交时不再要求身份验证令牌，展示值用平台昵称
        verify(stepUpTokenManager, never()).matches(any(), any(), any());
        verify(sysIdentityService).bindOAuth(USER_ID, IdentityType.FEISHU, "on_union", "张三", Map.of("openId", "ou_1"));
        assertThat(status.status()).isEqualTo(IdentityStatus.VERIFIED);
        assertThat(status.maskedValue()).isEqualTo("张三");
    }

    @Test
    void oauthUnbindOnlyRemovesIdentity() {
        givenStepUpPassed();
        when(sysIdentityService.unbind(USER_ID, IdentityType.WECOM))
            .thenReturn(identity(USER_ID, IdentityType.WECOM, "zhangsan"));
        SysIdentityUnbindDTO unbindDTO = new SysIdentityUnbindDTO();
        unbindDTO.setStepUpToken(STEP_UP_TOKEN);

        sysIdentityBindingService.unbind(IdentityType.WECOM, unbindDTO);

        verify(sysUserService, never()).updateVerifiedContact(anyLong(), any(), any());
        verify(sysMessageService, never()).send(any());
    }

    @Test
    void statusesListEnabledAndBoundOAuthPlatforms() {
        when(sysUserRepository.findById(USER_ID)).thenReturn(user(null, null));
        SysIdentity dingtalk = identity(USER_ID, IdentityType.DINGTALK, "union-1");
        when(sysIdentityService.listByUserId(USER_ID))
            .thenReturn(List.of(identity(USER_ID, IdentityType.ACCOUNT, "zhangsan"), dingtalk));
        when(sysOAuthLoginService.listEnabledIdentityTypes(null)).thenReturn(List.of(IdentityType.FEISHU));

        List<SysIdentityStatusVO> statuses = sysIdentityBindingService.listCurrentStatuses();

        // 钉钉已停用但仍有绑定，需要列出来让用户解绑；企业微信没启用也没绑定，不列出
        assertThat(statuses).extracting(SysIdentityStatusVO::identityType).containsExactly(IdentityType.ACCOUNT,
            IdentityType.EMAIL, IdentityType.PHONE, IdentityType.FEISHU, IdentityType.DINGTALK);
        assertThat(statuses.get(3).status()).isEqualTo(IdentityStatus.UNBOUND);
        assertThat(statuses.get(4).status()).isEqualTo(IdentityStatus.VERIFIED);
        assertThat(statuses.get(4).maskedValue()).isEqualTo("union-1");
    }

    /**
     * 当前会话已验证身份
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private void givenStepUpPassed() {
        when(sysLoginSessionService.getCurrentActiveSession()).thenReturn(session(USER_ID));
        when(stepUpTokenManager.matches(STEP_UP_TOKEN, USER_ID, SESSION_ID)).thenReturn(true);
    }

    /**
     * 读取发出的变更通知
     *
     * @return {@link MessageSendCommandDTO} 通知
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private MessageSendCommandDTO sentNotice() {
        ArgumentCaptor<MessageSendCommandDTO> captor = ArgumentCaptor.forClass(MessageSendCommandDTO.class);
        verify(sysMessageService).send(captor.capture());
        return captor.getValue();
    }

    /**
     * 构造登录会话
     *
     * @param userId 会话所属用户 ID
     * @return {@link SysLoginSession} 登录会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-22
     */
    private static SysLoginSession session(Long userId) {
        SysLoginSession session = SysLoginSession.builder().userId(userId).build();
        session.setId(SESSION_ID);
        return session;
    }

    /**
     * 构造已验证的身份
     *
     * @param userId       所属用户 ID
     * @param identityType 登录方式
     * @param identifier   存储格式的地址
     * @return {@link SysIdentity} 身份
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysIdentity identity(Long userId, IdentityType identityType, String identifier) {
        return SysIdentity.builder().userId(userId).identityType(identityType).identifier(identifier).verifiedFlag(1)
            .build();
    }

    /**
     * 构造当前用户
     *
     * @param email 资料里的邮箱
     * @param phone 资料里的手机号
     * @return {@link SysUser} 用户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysUser user(String email, String phone) {
        SysUser user = new SysUser();
        user.setId(USER_ID);
        user.setAccount("zhangsan");
        user.setEmail(email);
        user.setPhone(phone);
        return user;
    }

    /**
     * 构造绑定请求
     *
     * @param target 新地址
     * @param code   验证码
     * @return {@link SysIdentityBindDTO} 绑定请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysIdentityBindDTO bindDTO(String target, String code) {
        SysIdentityBindDTO bindDTO = new SysIdentityBindDTO();
        bindDTO.setStepUpToken(STEP_UP_TOKEN);
        bindDTO.setTarget(target);
        bindDTO.setCode(code);
        return bindDTO;
    }

    /**
     * 构造扫码绑定的授权请求
     *
     * @return {@link SysIdentityOAuthAuthorizeDTO} 授权请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static SysIdentityOAuthAuthorizeDTO oauthAuthorizeDTO() {
        SysIdentityOAuthAuthorizeDTO authorizeDTO = new SysIdentityOAuthAuthorizeDTO();
        authorizeDTO.setStepUpToken(STEP_UP_TOKEN);
        return authorizeDTO;
    }

    /**
     * 构造扫码绑定请求
     *
     * @return {@link SysIdentityOAuthBindDTO} 授权码为 code，state 为 state
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static SysIdentityOAuthBindDTO oauthBindDTO() {
        SysIdentityOAuthBindDTO bindDTO = new SysIdentityOAuthBindDTO();
        bindDTO.setCode("code");
        bindDTO.setState("state");
        return bindDTO;
    }

    /**
     * 构造用密码验证身份的请求
     *
     * @param password 当前密码
     * @return {@link SysIdentityStepUpDTO} 验证身份请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    private static SysIdentityStepUpDTO passwordStepUp(String password) {
        SysIdentityStepUpDTO stepUpDTO = new SysIdentityStepUpDTO();
        stepUpDTO.setIdentityType(IdentityType.ACCOUNT);
        stepUpDTO.setPassword(password);
        return stepUpDTO;
    }
}
