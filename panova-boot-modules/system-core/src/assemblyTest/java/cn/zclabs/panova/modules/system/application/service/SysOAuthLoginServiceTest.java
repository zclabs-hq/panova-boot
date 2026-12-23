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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.security.token.OAuthPurpose;
import cn.zclabs.panova.infrastructure.security.token.OAuthStateManager;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import cn.zclabs.panova.modules.system.domain.setting.WeChatLoginSetting;
import cn.zclabs.panova.modules.system.controller.vo.oauth.SysOAuthAuthorizeVO;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginClient;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginDriver;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginException;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;

import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 扫码登录的登录页平台列表、授权参数，以及授权码换取前的 state 与平台开关核对
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
class SysOAuthLoginServiceTest {

    /**
     * 飞书回调地址，前端部署在子路径下
     */
    private static final String REDIRECT_URI = "https://admin.example.com/panova/auth/callback/feishu";

    /**
     * 已开启的飞书配置
     */
    private static final OAuthLoginSetting FEISHU = new OAuthLoginSetting(true, REDIRECT_URI, "cli_1", null, "cipher");

    /**
     * 设置取值用例替身
     */
    private SysSettingValueService settingValueService;

    /**
     * 驱动登记与客户端缓存
     */
    private OAuthLoginRegistry registry;

    /**
     * 一次性 state
     */
    private OAuthStateManager stateManager;

    /**
     * 飞书客户端
     */
    private OAuthLoginClient client;

    /**
     * 被测对象
     */
    private SysOAuthLoginService service;

    @BeforeEach
    void setUp() {
        settingValueService = mock(SysSettingValueService.class);
        registry = mock(OAuthLoginRegistry.class);
        stateManager = mock(OAuthStateManager.class);
        client = mock(OAuthLoginClient.class);
        when(registry.findDriver(IdentityType.FEISHU)).thenReturn(mock(OAuthLoginDriver.class));
        when(registry.client(IdentityType.FEISHU, FEISHU, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB)).thenReturn(client);
        givenSetting(FEISHU);
        service = new SysOAuthLoginService(settingValueService, registry, stateManager);
    }

    @Test
    void loginPageListsOnlyEnabledPlatformsWithDriver() {
        OAuthLoginSetting wecom = new OAuthLoginSetting(true, null, "corp", "1000002", "cipher");
        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(
            LoginIdentitySetting.defaultSetting().withOAuthLogins(wecom, FEISHU, OAuthLoginSetting.defaultSetting()));

        assertThat(service.listEnabledIdentityTypes(null)).containsExactly(IdentityType.FEISHU);
    }

    @Test
    void authorizeIssuesStateForPurpose() {
        when(stateManager.issue("feishu", OAuthPurpose.LOGIN, null, null, "WEB")).thenReturn("state-1");
        when(client.authorize("state-1", REDIRECT_URI)).thenReturn(new cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO("https://passport.feishu.cn/?state=state-1", null, null));

        SysOAuthAuthorizeVO authorize = service.authorizeLogin(IdentityType.FEISHU, null);

        assertThat(authorize).isEqualTo(new SysOAuthAuthorizeVO(IdentityType.FEISHU, "state-1",
            "https://passport.feishu.cn/?state=state-1", 300L, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB, null, null));
    }

    @Test
    void stateIssuedForBindingCannotLogIn() {
        when(stateManager.consume("state-1"))
            .thenReturn(Optional.of(new OAuthStateManager.IssuedState("feishu", OAuthPurpose.BIND, 7L, 99L, "WEB")));

        assertThatThrownBy(this::exchangeForLogin)
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @Test
    void disabledPlatformCannotExchange() {
        givenLoginState();
        givenSetting(new OAuthLoginSetting(false, REDIRECT_URI, "cli_1", null, "cipher"));

        assertThatThrownBy(this::exchangeForLogin)
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.unavailable"));
        verify(client, never()).exchange(any(), any());
    }

    @Test
    void unusableConfigIsShownAsUnavailable() {
        givenLoginState();
        when(registry.client(IdentityType.FEISHU, FEISHU, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB)).thenThrow(BizException.i18n("common.secret.invalid"));

        assertThatThrownBy(this::exchangeForLogin)
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.unavailable"));
    }

    @Test
    void platformErrorIsHiddenFromUser() {
        givenLoginState();
        when(client.exchange("code", REDIRECT_URI)).thenThrow(new OAuthLoginException("飞书换取用户令牌失败 code=20003"));

        assertThatThrownBy(this::exchangeForLogin)
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.exchange.failed");
                assertThat(ex.getMessage()).doesNotContain("20003");
            });
    }

    @Test
    void exchangedSubjectIsNormalized() {
        givenLoginState();
        when(client.exchange("code", REDIRECT_URI)).thenReturn(new OAuthUserProfileDTO(" on_union ", "张三", Map.of()));

        OAuthUserProfileDTO profile = exchangeForLogin();

        assertThat(profile.subject()).isEqualTo("on_union");
        assertThat(profile.displayName()).isEqualTo("张三");
    }

    private OAuthUserProfileDTO exchangeForLogin() {
        return service.exchangeLogin(IdentityType.FEISHU, "code", "state-1", null);
    }

    private void givenLoginState() {
        when(stateManager.consume("state-1"))
            .thenReturn(Optional.of(new OAuthStateManager.IssuedState("feishu", OAuthPurpose.LOGIN, null, null, "WEB")));
    }

    private void givenSetting(OAuthLoginSetting feishu) {
        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting()
            .withOAuthLogins(OAuthLoginSetting.defaultSetting(), feishu, OAuthLoginSetting.defaultSetting()));
    }
    @Test
    void wechatAppsAreEnabledIndependently() {
        givenWeChatSetting(OAuthLoginSetting.defaultSetting(), FEISHU);
        assertThat(service.listEnabledIdentityTypes("WEB")).doesNotContain(IdentityType.WECHAT);
        assertThat(service.listEnabledIdentityTypes("MOBILE_APP")).contains(IdentityType.WECHAT);
    }

    @Test
    void omittedWechatDeviceUsesWeb() {
        givenWeChatSetting(FEISHU, OAuthLoginSetting.defaultSetting());
        when(registry.client(IdentityType.WECHAT, FEISHU, LoginDevice.WEB)).thenReturn(client);
        when(stateManager.issue("wechat", OAuthPurpose.LOGIN, null, null, "WEB")).thenReturn("web-state");
        when(client.authorize("web-state", REDIRECT_URI)).thenReturn(
            new cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO("https://example.com", null, null));
        assertThat(service.authorizeLogin(IdentityType.WECHAT, null).loginDevice()).isSameAs(LoginDevice.WEB);
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.ValueSource(strings = {"PDA_APP", "unknown", ""})
    void wechatRejectsUnsupportedDevices(String device) {
        assertThatThrownBy(() -> service.authorizeLogin(IdentityType.WECHAT, device))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.device.invalid"));
    }

    @Test
    void webStateCannotBeSubmittedAsMobile() {
        when(stateManager.consume("state-1")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.LOGIN, null, null, "WEB")));
        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "state-1", "MOBILE_APP"))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @Test
    void mobileBindingUsesDeviceFromStateAndCannotBeReplayed() {
        givenWeChatSetting(OAuthLoginSetting.defaultSetting(), FEISHU);
        when(registry.client(IdentityType.WECHAT, FEISHU, LoginDevice.MOBILE_APP)).thenReturn(client);
        when(stateManager.consume("state-1")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.BIND, 7L, 99L, "MOBILE_APP"))).thenReturn(Optional.empty());
        when(client.exchange("code", REDIRECT_URI)).thenReturn(new OAuthUserProfileDTO("same-union", null, Map.of()));
        assertThat(service.exchangeBind(IdentityType.WECHAT, "code", "state-1", 7L, 99L).subject())
            .isEqualTo("same-union");
        assertThatThrownBy(() -> service.exchangeBind(IdentityType.WECHAT, "code", "state-1", 7L, 99L))
            .isInstanceOf(BizException.class);
    }

    @ParameterizedTest
    @EnumSource(value = LoginDevice.class, names = {"WEB", "MOBILE_APP", "MINI_PROGRAM"})
    void expiredOrReplayedStateCannotExchangeCode(LoginDevice device) {
        when(stateManager.consume("expired")).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "expired", device.name()))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @org.junit.jupiter.params.ParameterizedTest
    @org.junit.jupiter.params.provider.CsvSource({"8,99", "7,100"})
    void bindingStateCannotMoveToAnotherUserOrSession(Long userId, Long sessionId) {
        when(stateManager.consume("state-1")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.BIND, 7L, 99L, "MOBILE_APP")));
        assertThatThrownBy(() -> service.exchangeBind(IdentityType.WECHAT, "code", "state-1", userId, sessionId))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @Test
    void stateForAnotherProviderCannotLogInWithWechat() {
        givenLoginState();
        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "state-1", "WEB"))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @ParameterizedTest
    @EnumSource(value = IdentityType.class, names = {"WECOM", "FEISHU", "DINGTALK"})
    void legacyLoginStateWithoutDeviceCanLogInOnMobile(IdentityType type) {
        givenExistingProvider(type, LoginDevice.MOBILE_APP);
        var issued = JsonUtils.fromJson("""
            {"provider":"%s","purpose":"LOGIN","userId":null,"sessionId":null}
            """.formatted(type.oauthProvider()), OAuthStateManager.IssuedState.class);
        assertThat(issued).isNotNull();
        when(stateManager.consume("legacy")).thenReturn(Optional.of(issued));

        assertThat(service.exchangeLogin(type, "code", "legacy", "MOBILE_APP").subject()).isEqualTo("same-union");
        verify(registry).client(type, FEISHU, LoginDevice.MOBILE_APP);
    }

    @ParameterizedTest
    @CsvSource({"WECOM,WEB,MOBILE_APP", "FEISHU,WEB,MOBILE_APP", "DINGTALK,WEB,MOBILE_APP", "FEISHU,MOBILE_APP,WEB"})
    void existingProvidersKeepTheRequestedLoginDevice(IdentityType type, LoginDevice issuedDevice,
                                                      LoginDevice requestedDevice) {
        givenExistingProvider(type, requestedDevice);
        when(stateManager.consume("state-1")).thenReturn(Optional.of(new OAuthStateManager.IssuedState(
            type.oauthProvider(), OAuthPurpose.LOGIN, null, null, issuedDevice.name())));

        assertThat(service.exchangeLogin(type, "code", "state-1", requestedDevice.name()).subject())
            .isEqualTo("same-union");
        verify(registry).client(type, FEISHU, requestedDevice);
    }

    @ParameterizedTest
    @EnumSource(value = IdentityType.class, names = {"WECOM", "FEISHU", "DINGTALK"})
    void legacyBindingStateWithoutDeviceStillWorks(IdentityType type) {
        givenExistingProvider(type, LoginDevice.WEB);
        var issued = JsonUtils.fromJson("""
            {"provider":"%s","purpose":"BIND","userId":7,"sessionId":99}
            """.formatted(type.oauthProvider()), OAuthStateManager.IssuedState.class);
        assertThat(issued).isNotNull();
        when(stateManager.consume("legacy")).thenReturn(Optional.of(issued));

        assertThat(service.exchangeBind(type, "code", "legacy", 7L, 99L).subject()).isEqualTo("same-union");
    }

    @ParameterizedTest
    @CsvSource({"feishu,BIND,8,99", "feishu,BIND,7,100", "wecom,BIND,7,99", "feishu,LOGIN,7,99"})
    void legacyBindingStateStillChecksItsContext(String provider, OAuthPurpose purpose, Long userId, Long sessionId) {
        when(stateManager.consume("legacy")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState(provider, purpose, userId, sessionId, null)));

        assertThatThrownBy(() -> service.exchangeBind(IdentityType.FEISHU, "code", "legacy", 7L, 99L))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"WEB,MOBILE_APP", "MOBILE_APP,WEB"})
    void wechatStillRejectsCrossDeviceLogin(String issuedDevice, String requestedDevice) {
        when(stateManager.consume("state-1")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.LOGIN, null, null, issuedDevice)));

        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "state-1", requestedDevice))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @Test
    void wechatStateCannotOmitTheDevice() {
        when(stateManager.consume("legacy")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.LOGIN, null, null, null)));

        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "legacy", "WEB"))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    private void givenExistingProvider(IdentityType type, LoginDevice device) {
        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting()
            .withOAuthLogins(FEISHU, FEISHU, FEISHU));
        when(registry.findDriver(type)).thenReturn(mock(OAuthLoginDriver.class));
        when(registry.client(type, FEISHU, device)).thenReturn(client);
        when(client.exchange("code", REDIRECT_URI)).thenReturn(new OAuthUserProfileDTO("same-union", null, Map.of()));
    }

    private void givenWeChatSetting(OAuthLoginSetting web, OAuthLoginSetting mobile) {
        when(registry.findDriver(IdentityType.WECHAT)).thenReturn(mock(OAuthLoginDriver.class));
        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting()
            .toBuilder().wechatLogin(new WeChatLoginSetting(web, mobile, null)).build());
    }

    @Test
    void miniProgramCanBeEnabledWithoutWebsiteOrApp() {
        var mini = new OAuthLoginSetting(true, null, "mini-app", null, "cipher");
        givenMiniProgramSetting(mini);
        assertThat(service.listEnabledIdentityTypes("MINI_PROGRAM")).containsExactly(IdentityType.WECHAT);
        assertThat(service.listEnabledIdentityTypes("WEB")).doesNotContain(IdentityType.WECHAT);
        assertThat(service.listEnabledIdentityTypes("MOBILE_APP")).doesNotContain(IdentityType.WECHAT);
        assertThat(service.listEnabledIdentityTypes("PDA_APP")).doesNotContain(IdentityType.WECHAT);
        when(registry.client(IdentityType.WECHAT, mini, LoginDevice.MINI_PROGRAM)).thenReturn(client);
        when(stateManager.issue("wechat", OAuthPurpose.LOGIN, null, null, "MINI_PROGRAM")).thenReturn("mini-state");
        when(client.authorize("mini-state", null)).thenReturn(
            new cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO(null, null, null));

        var authorization = service.authorizeLogin(IdentityType.WECHAT, "MINI_PROGRAM");

        assertThat(authorization.loginDevice()).isEqualTo(LoginDevice.MINI_PROGRAM);
        assertThat(authorization.state()).isEqualTo("mini-state");
        assertThat(authorization.authorizeUrl()).isNull();
        assertThat(authorization.appId()).isNull();
        assertThat(authorization.scope()).isNull();
    }

    @Test
    void miniProgramStateIsConsumedOnceAndBindingUsesItsDevice() {
        var mini = new OAuthLoginSetting(true, null, "mini-app", null, "cipher");
        givenMiniProgramSetting(mini);
        when(registry.client(IdentityType.WECHAT, mini, LoginDevice.MINI_PROGRAM)).thenReturn(client);
        when(client.exchange("code", null)).thenReturn(new OAuthUserProfileDTO("same-union", null, Map.of()));
        when(stateManager.consume("login")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.LOGIN, null, null, "MINI_PROGRAM")))
            .thenReturn(Optional.empty());
        when(stateManager.consume("bind")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.BIND, 7L, 99L, "MINI_PROGRAM")));
        assertThat(service.exchangeLogin(IdentityType.WECHAT, "code", "login", "MINI_PROGRAM").subject())
            .isEqualTo("same-union");
        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "login", "MINI_PROGRAM"))
            .isInstanceOf(BizException.class);
        assertThat(service.exchangeBind(IdentityType.WECHAT, "code", "bind", 7L, 99L).subject())
            .isEqualTo("same-union");
    }

    @ParameterizedTest
    @CsvSource({"WEB,MINI_PROGRAM", "MOBILE_APP,MINI_PROGRAM", "MINI_PROGRAM,WEB", "MINI_PROGRAM,MOBILE_APP"})
    void miniProgramCannotReuseAnotherDeviceState(String issuedDevice, String requestedDevice) {
        when(stateManager.consume("state-1")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.LOGIN, null, null, issuedDevice)));
        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "state-1", requestedDevice))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @ParameterizedTest
    @CsvSource({"BIND,8,99", "BIND,7,100", "LOGIN,7,99"})
    void miniProgramBindingChecksPurposeUserAndSession(OAuthPurpose purpose, Long userId, Long sessionId) {
        when(stateManager.consume("bind")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", purpose, userId, sessionId, "MINI_PROGRAM")));
        assertThatThrownBy(() -> service.exchangeBind(IdentityType.WECHAT, "code", "bind", 7L, 99L))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("auth.oauth.state.invalid"));
        verify(client, never()).exchange(any(), any());
    }

    @Test
    void miniProgramUnionIdHintIsNotReplacedByTheGenericPlatformError() {
        var mini = new OAuthLoginSetting(true, null, "mini-app", null, "cipher");
        givenMiniProgramSetting(mini);
        when(registry.client(IdentityType.WECHAT, mini, LoginDevice.MINI_PROGRAM)).thenReturn(client);
        when(stateManager.consume("login")).thenReturn(Optional.of(
            new OAuthStateManager.IssuedState("wechat", OAuthPurpose.LOGIN, null, null, "MINI_PROGRAM")));
        when(client.exchange("code", null)).thenThrow(BizException.i18n("auth.oauth.wechat.union-id.missing"));
        assertThatThrownBy(() -> service.exchangeLogin(IdentityType.WECHAT, "code", "login", "MINI_PROGRAM"))
            .isInstanceOfSatisfying(BizException.class,
                error -> assertThat(error.getMessageKey()).isEqualTo("auth.oauth.wechat.union-id.missing"));
    }

    private void givenMiniProgramSetting(OAuthLoginSetting mini) {
        when(registry.findDriver(IdentityType.WECHAT)).thenReturn(mock(OAuthLoginDriver.class));
        when(settingValueService.getPlatformLoginIdentitySetting()).thenReturn(LoginIdentitySetting.defaultSetting()
            .toBuilder().wechatLogin(new WeChatLoginSetting(null, null, mini)).build());
    }

}
