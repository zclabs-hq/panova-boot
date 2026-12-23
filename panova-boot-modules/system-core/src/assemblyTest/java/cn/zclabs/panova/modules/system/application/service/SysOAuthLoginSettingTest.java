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
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssemblerImpl;
import cn.zclabs.panova.modules.system.application.dto.setting.SysSettingValueSaveDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysSettingValue;
import cn.zclabs.panova.modules.system.domain.enums.SettingDefinitionType;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.domain.setting.LoginIdentitySetting;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validation;
import jakarta.validation.ValidatorFactory;
import java.util.Objects;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 扫码登录配置作为登录身份策略字段保存：新密钥加密、留空或掩码沿用原密文，开启的平台检查插件、回调地址和配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
class SysOAuthLoginSettingTest {

    /**
     * 设置组标识
     */
    private static final String KEY = LoginIdentitySetting.SETTING_KEY;

    /**
     * 飞书回调地址，前端部署在子路径下
     */
    private static final String REDIRECT_URI = "https://admin.example.com/panova/auth/callback/feishu";

    /**
     * 校验器工厂
     */
    private final ValidatorFactory validatorFactory = Validation.buildDefaultValidatorFactory();

    /**
     * 设置取值仓储替身
     */
    private final SysSettingValueRepository repository = mock(SysSettingValueRepository.class);

    /**
     * 驱动登记替身
     */
    private final OAuthLoginRegistry registry = mock(OAuthLoginRegistry.class);

    /**
     * 密钥加密替身
     */
    private final SecretCipher cipher = mock(SecretCipher.class);

    /**
     * 被测用例
     */
    private SysSettingValueService service;

    @BeforeEach
    void setUp() {
        SysSettingDefinitionService definitionService = mock(SysSettingDefinitionService.class);
        when(definitionService.getRequired(SettingDefinitionType.LOGIN_IDENTITY_POLICY))
            .thenReturn(SysSettingDefinition.builder()
                .settingKey(KEY)
                .defaultValue(JsonUtils.toJson(LoginIdentitySetting.defaultSetting()))
                .build());
        // 已保存的飞书配置带有密钥密文
        LoginIdentitySetting stored = LoginIdentitySetting.defaultSetting().withOAuthLogins(
            OAuthLoginSetting.defaultSetting(),
            new OAuthLoginSetting(false, REDIRECT_URI, "cli_1", null, "stored-cipher"),
            OAuthLoginSetting.defaultSetting());
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, JsonUtils.toJson(stored)));
        // 假密文只带明文长度，用来确认写库的内容里没有明文，且明文已去掉首尾空白
        when(cipher.encrypt(anyString()))
            .thenAnswer(invocation -> "cipher-" + invocation.<String>getArgument(0).length());
        service = new SysSettingValueService(mock(SysFileRepository.class), repository,
            mock(OperationLogRecorder.class, RETURNS_MOCKS),
            definitionService, new SysSettingAssemblerImpl(), mock(SettingViewCache.class),
            cipher, validatorFactory.getValidator(), registry, mock(CapabilityRegistry.class));
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
        validatorFactory.close();
    }

    @Test
    void maskedOrBlankSecretKeepsTheStoredCipher() {
        OAuthLoginSetting masked = savedFeishu(feishu(true, REDIRECT_URI, Chars.MASK));
        OAuthLoginSetting blank = savedFeishu(feishu(true, REDIRECT_URI, " "));

        assertThat(masked.appSecret()).isEqualTo("stored-cipher");
        assertThat(blank.appSecret()).isEqualTo("stored-cipher");
        verify(cipher, never()).encrypt(anyString());
        verify(registry, atLeastOnce()).open(IdentityType.FEISHU, masked, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB);
    }

    @Test
    void newSecretIsSavedEncrypted() {
        OAuthLoginSetting saved = savedFeishu(feishu(true, REDIRECT_URI, " new-secret "));

        assertThat(saved.appSecret()).isEqualTo("cipher-10");
    }

    @Test
    void disabledPlatformIsNotChecked() {
        OAuthLoginSetting saved = savedFeishu(feishu(false, null, null));

        assertThat(saved.enabled()).isFalse();
        verify(registry, never()).requireDriver(any());
        verify(registry, never()).open(any(), any(), any());
    }

    @Test
    void enablingPlatformWithoutPluginIsRejected() {
        when(registry.requireDriver(IdentityType.FEISHU))
            .thenThrow(BizException.i18n("system.oauth.provider.unavailable", "飞书"));

        assertRejected("system.oauth.provider.unavailable", feishu(true, REDIRECT_URI, "secret"));
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "https://admin.example.com/auth/callback/dingtalk",
        "https://admin.example.com/auth/callback/feishu?next=/",
        "https://admin.example.com/auth/callback/feishu#top",
        "/auth/callback/feishu",
        "javascript:alert(1)//auth/callback/feishu",
        "https://user@admin.example.com/auth/callback/feishu"
    })
    void redirectUriMustPointToPlatformCallbackPage(String redirectUri) {
        assertRejected("system.oauth.redirect-uri.invalid", feishu(true, redirectUri, "secret"));
    }

    @Test
    void incompleteConfigIsRejected() {
        when(registry.open(eq(IdentityType.FEISHU), any(), eq(cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB)))
            .thenThrow(BizException.i18n("common.field.required", "App ID"));

        assertRejected("common.field.required", feishu(true, REDIRECT_URI, "secret"));
    }

    @Test
    void viewReturnsOnlyTheSecretMask() {
        SysSettingAssemblerImpl assembler = new SysSettingAssemblerImpl();

        assertThat(assembler.toVO(new OAuthLoginSetting(true, REDIRECT_URI, "cli_1", null, "cipher")).appSecret())
            .isEqualTo(Chars.MASK);
        assertThat(assembler.toVO(OAuthLoginSetting.defaultSetting()).appSecret()).isNull();
    }

    /**
     * 保存只改了飞书配置的登录身份策略，返回写库的飞书配置
     *
     * @param feishu 提交的飞书配置
     * @return {@link OAuthLoginSetting} 写库的飞书配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private OAuthLoginSetting savedFeishu(Map<String, Object> feishu) {
        service.savePlatform(saveDTO(feishu));
        ArgumentCaptor<SysSettingValue> saved = ArgumentCaptor.forClass(SysSettingValue.class);
        verify(repository, atLeastOnce()).save(saved.capture());
        String json = saved.getValue().getSettingValue();
        assertThat(json).doesNotContain("new-secret");
        return Objects.requireNonNull(JsonUtils.fromJson(json, LoginIdentitySetting.class)).feishuLogin();
    }

    /**
     * 断言保存被拒绝且没有写库
     *
     * @param messageKey 期望的提示 key
     * @param feishu     提交的飞书配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private void assertRejected(String messageKey, Map<String, Object> feishu) {
        Throwable thrown = catchThrowable(() -> service.savePlatform(saveDTO(feishu)));

        assertThat(thrown).isInstanceOfSatisfying(BizException.class,
            ex -> assertThat(ex.getMessageKey()).isEqualTo(messageKey));
        verify(repository, never()).save(any());
        verify(repository, never()).update(any());
    }

    /**
     * 构造登录身份策略的保存请求，企业微信和钉钉保持默认
     *
     * @param feishu 提交的飞书配置
     * @return {@link SysSettingValueSaveDTO} 保存请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static SysSettingValueSaveDTO saveDTO(Map<String, Object> feishu) {
        Map<String, Object> value = new HashMap<>();
        value.put("emailLoginEnabled", false);
        value.put("phoneLoginEnabled", false);
        value.put("rememberMeEnabled", true);
        value.put("wecomLogin", Map.of("enabled", false));
        value.put("feishuLogin", feishu);
        value.put("dingtalkLogin", Map.of("enabled", false));
        return new SysSettingValueSaveDTO(KEY, value, null, null, null, null, null);
    }

    /**
     * 构造提交的飞书配置
     *
     * @param enabled     是否开启
     * @param redirectUri 回调地址
     * @param appSecret   应用密钥
     * @return {@link Map} 配置字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static Map<String, Object> feishu(boolean enabled, String redirectUri, String appSecret) {
        Map<String, Object> feishu = new HashMap<>();
        feishu.put("enabled", enabled);
        feishu.put("redirectUri", redirectUri);
        feishu.put("appId", "cli_1");
        feishu.put("appSecret", appSecret);
        return feishu;
    }
    @Test
    void oldSettingsWithoutWechatStayDisabled() {
        Map<String, Object> value = JsonUtils.toObjectMap(JsonUtils.toJson(LoginIdentitySetting.defaultSetting()));
        value.remove("wechatLogin");
        var old = JsonUtils.fromJson(JsonUtils.toJson(value), LoginIdentitySetting.class);
        assertThat(old).isNotNull();
        assertThat(old.wechatLogin().web().enabled()).isFalse();
        assertThat(old.wechatLogin().mobileApp().enabled()).isFalse();
        assertThat(old.wechatLogin().miniProgram().enabled()).isFalse();
    }

    @Test
    void wechatSecretsAreEncryptedAndMaskedSeparately() {
        var web = new OAuthLoginSetting(true, "https://admin.example.com/auth/callback/wechat", "web-app", null, "web-secret");
        var mobile = new OAuthLoginSetting(true, null, "mobile-app", null, "mobile-secret");
        var mini = new OAuthLoginSetting(true, null, "mini-app", null, "mini-secret");
        var submitted = LoginIdentitySetting.defaultSetting().toBuilder()
            .wechatLogin(new cn.zclabs.panova.modules.system.domain.setting.WeChatLoginSetting(web, mobile, mini)).build();
        Map<String, Object> value = JsonUtils.toObjectMap(JsonUtils.toJson(submitted));
        service.savePlatform(new SysSettingValueSaveDTO(KEY, value, null, null, null, null, null));
        ArgumentCaptor<SysSettingValue> saved = ArgumentCaptor.forClass(SysSettingValue.class);
        verify(repository).save(saved.capture());
        var actual = JsonUtils.fromJson(saved.getValue().getSettingValue(), LoginIdentitySetting.class);
        assertThat(actual.wechatLogin().web().appSecret()).isEqualTo("cipher-10");
        assertThat(actual.wechatLogin().mobileApp().appSecret()).isEqualTo("cipher-13");
        assertThat(actual.wechatLogin().miniProgram().appSecret()).isEqualTo("cipher-11");
        var view = new SysSettingAssemblerImpl().toVO(actual);
        assertThat(view.wechatLogin().web().appSecret()).isEqualTo(Chars.MASK);
        assertThat(view.wechatLogin().mobileApp().appSecret()).isEqualTo(Chars.MASK);
        assertThat(view.wechatLogin().miniProgram().appSecret()).isEqualTo(Chars.MASK);
        assertThat(JsonUtils.toJson(view)).doesNotContain("web-secret", "mobile-secret", "mini-secret", "cipher-");
        verify(registry).open(IdentityType.WECHAT, actual.wechatLogin().web(), cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB);
        verify(registry).open(IdentityType.WECHAT, actual.wechatLogin().mobileApp(), cn.zclabs.panova.modules.system.api.enums.LoginDevice.MOBILE_APP);
        verify(registry).open(IdentityType.WECHAT, actual.wechatLogin().miniProgram(), cn.zclabs.panova.modules.system.api.enums.LoginDevice.MINI_PROGRAM);
    }

    @Test
    void wechatBlankAndMaskedSecretsKeepTheirOwnStoredValues() {
        var stored = LoginIdentitySetting.defaultSetting().toBuilder().wechatLogin(
            new cn.zclabs.panova.modules.system.domain.setting.WeChatLoginSetting(
                new OAuthLoginSetting(false, null, "web", null, "web-cipher"),
                new OAuthLoginSetting(false, null, "mobile", null, "mobile-cipher"),
                new OAuthLoginSetting(false, null, "mini", null, "mini-cipher"))).build();
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, JsonUtils.toJson(stored)));
        Map<String, Object> value = JsonUtils.toObjectMap(JsonUtils.toJson(LoginIdentitySetting.defaultSetting()));
        value.put("wechatLogin", Map.of(
            "web", Map.of("enabled", false, "appSecret", Chars.MASK),
            "mobileApp", Map.of("enabled", false, "appSecret", " "),
            "miniProgram", Map.of("enabled", false, "appSecret", Chars.MASK)));
        service.savePlatform(new SysSettingValueSaveDTO(KEY, value, null, null, null, null, null));
        ArgumentCaptor<SysSettingValue> saved = ArgumentCaptor.forClass(SysSettingValue.class);
        verify(repository).save(saved.capture());
        var actual = JsonUtils.fromJson(saved.getValue().getSettingValue(), LoginIdentitySetting.class);
        assertThat(actual.wechatLogin().web().appSecret()).isEqualTo("web-cipher");
        assertThat(actual.wechatLogin().mobileApp().appSecret()).isEqualTo("mobile-cipher");
        assertThat(actual.wechatLogin().miniProgram().appSecret()).isEqualTo("mini-cipher");
        verify(cipher, never()).encrypt(anyString());
    }

    @Test
    void settingsSavedBeforeMiniProgramsKeepWebsiteAndAppCredentials() {
        var old = JsonUtils.fromJson("""
            {"web":{"enabled":true,"appId":"web","appSecret":"web-cipher"},
             "mobileApp":{"enabled":true,"appId":"mobile","appSecret":"mobile-cipher"}}
            """, cn.zclabs.panova.modules.system.domain.setting.WeChatLoginSetting.class);
        assertThat(old).isNotNull();
        assertThat(old.web().appSecret()).isEqualTo("web-cipher");
        assertThat(old.mobileApp().appSecret()).isEqualTo("mobile-cipher");
        assertThat(old.miniProgram().enabled()).isFalse();
        assertThat(old.miniProgram().appSecret()).isNull();
        var policy = LoginIdentitySetting.defaultSetting().toBuilder().wechatLogin(old).build();
        assertThat(policy.oauthLogin(IdentityType.WECHAT, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB))
            .isEqualTo(old.web());
        assertThat(policy.oauthLogin(IdentityType.WECHAT, cn.zclabs.panova.modules.system.api.enums.LoginDevice.MINI_PROGRAM))
            .isEqualTo(old.miniProgram());
        assertThat(policy.oauthLogin(IdentityType.WECHAT, cn.zclabs.panova.modules.system.api.enums.LoginDevice.PDA_APP))
            .isNull();
    }

    @Test
    void oldRequestWithoutMiniProgramKeepsTheStoredConfiguration() {
        var stored = givenStoredMiniProgram();
        Map<String, Object> value = oldLoginPolicyPayload();
        value.put("rememberMeEnabled", false);

        var saved = savedPolicy(value);

        assertThat(saved.rememberMeEnabled()).isFalse();
        assertThat(saved.wechatLogin().miniProgram()).isEqualTo(stored.wechatLogin().miniProgram());
        verify(cipher, never()).encrypt(anyString());
        verify(registry, never()).open(any(), any(), any());
    }

    @Test
    void oldRequestWithoutWechatKeepsTheStoredMiniProgram() {
        var stored = givenStoredMiniProgram();
        Map<String, Object> value = oldLoginPolicyPayload();
        value.remove("wechatLogin");

        assertThat(savedPolicy(value).wechatLogin().miniProgram()).isEqualTo(stored.wechatLogin().miniProgram());
    }

    @Test
    void explicitMiniProgramCredentialsAreUpdated() {
        givenStoredMiniProgram();
        Map<String, Object> value = oldLoginPolicyPayload();
        value.put("wechatLogin", Map.of("web", Map.of("enabled", false), "mobileApp", Map.of("enabled", false),
            "miniProgram", Map.of("enabled", true, "appId", "new-mini", "appSecret", "new-secret")));

        var mini = savedPolicy(value).wechatLogin().miniProgram();

        assertThat(mini.enabled()).isTrue();
        assertThat(mini.appId()).isEqualTo("new-mini");
        assertThat(mini.appSecret()).isEqualTo("cipher-10");
        verify(registry).open(IdentityType.WECHAT, mini, cn.zclabs.panova.modules.system.api.enums.LoginDevice.MINI_PROGRAM);
    }

    @Test
    void explicitMiniProgramDisableIsAppliedAndKeepsTheMaskedSecret() {
        var stored = givenStoredMiniProgram();
        Map<String, Object> value = oldLoginPolicyPayload();
        value.put("wechatLogin", Map.of("web", Map.of("enabled", false), "mobileApp", Map.of("enabled", false),
            "miniProgram", Map.of("enabled", false, "appId", "mini-app", "appSecret", Chars.MASK)));

        var mini = savedPolicy(value).wechatLogin().miniProgram();

        assertThat(mini.enabled()).isFalse();
        assertThat(mini.appId()).isEqualTo("mini-app");
        assertThat(mini.appSecret()).isEqualTo(stored.wechatLogin().miniProgram().appSecret());
        verify(cipher, never()).encrypt(anyString());
    }

    @Test
    void explicitNullMiniProgramStillUsesTheDefaultConfiguration() {
        var stored = givenStoredMiniProgram();
        Map<String, Object> value = oldLoginPolicyPayload();
        Map<String, Object> wechat = new HashMap<>();
        wechat.put("web", Map.of("enabled", false));
        wechat.put("mobileApp", Map.of("enabled", false));
        wechat.put("miniProgram", null);
        value.put("wechatLogin", wechat);

        var mini = savedPolicy(value).wechatLogin().miniProgram();

        assertThat(mini.enabled()).isFalse();
        assertThat(mini.appId()).isNull();
        assertThat(mini.appSecret()).isEqualTo(stored.wechatLogin().miniProgram().appSecret());
    }

    private LoginIdentitySetting givenStoredMiniProgram() {
        var stored = LoginIdentitySetting.defaultSetting().toBuilder().wechatLogin(
            new cn.zclabs.panova.modules.system.domain.setting.WeChatLoginSetting(null, null,
                new OAuthLoginSetting(true, null, "mini-app", null, "mini-cipher"))).build();
        when(repository.findValuesByScopeAndKeys(eq(0), eq(0L), eq(Set.of(KEY))))
            .thenReturn(Map.of(KEY, JsonUtils.toJson(stored)));
        return stored;
    }

    private static Map<String, Object> oldLoginPolicyPayload() {
        Map<String, Object> value = JsonUtils.toObjectMap(JsonUtils.toJson(LoginIdentitySetting.defaultSetting()));
        value.put("wechatLogin", Map.of("web", Map.of("enabled", false), "mobileApp", Map.of("enabled", false)));
        return value;
    }

    private LoginIdentitySetting savedPolicy(Map<String, Object> value) {
        service.savePlatform(new SysSettingValueSaveDTO(KEY, value, null, null, null, null, null));
        ArgumentCaptor<SysSettingValue> saved = ArgumentCaptor.forClass(SysSettingValue.class);
        verify(repository).save(saved.capture());
        return JsonUtils.fromJson(saved.getValue().getSettingValue(), LoginIdentitySetting.class);
    }

}
