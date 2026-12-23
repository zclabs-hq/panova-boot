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

package cn.zclabs.panova.modules.system.infrastructure.oauth;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.domain.setting.OAuthLoginSetting;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginClient;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginDriver;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthLoginConfigDTO;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;
import org.junit.jupiter.api.Test;
import org.springframework.context.MessageSourceResolvable;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 扫码登录驱动的登记、配置错误的字段名翻译，以及按配置内容缓存客户端
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
class OAuthLoginRegistryTest {

    @Test
    void duplicateProviderFailsStartup() {
        SecretCipher cipher = mock(SecretCipher.class);
        List<OAuthLoginDriver> drivers = List.of(new StubDriver("feishu"), new StubDriver("feishu"));

        assertThatThrownBy(() -> new OAuthLoginRegistry(drivers, cipher))
            .isInstanceOf(IllegalStateException.class)
            .hasMessageContaining("feishu");
    }

    @Test
    void providerWithoutIdentityTypeIsIgnored() {
        OAuthLoginRegistry registry = new OAuthLoginRegistry(
            List.of(new StubDriver("unknown"), new StubDriver("dingtalk")), mock(SecretCipher.class));

        assertThat(registry.findDriver(IdentityType.DINGTALK)).isNotNull();
        assertThat(registry.findDriver(IdentityType.FEISHU)).isNull();
        assertThatThrownBy(() -> registry.requireDriver(IdentityType.FEISHU))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.oauth.provider.unavailable"));
    }

    @Test
    void missingConfigIsReportedWithPlatformFieldName() {
        OAuthLoginRegistry registry = new OAuthLoginRegistry(List.of(new StubDriver("feishu")), mock(SecretCipher.class));

        OAuthLoginSetting setting = new OAuthLoginSetting(true, null, "cli_1", null, null);

        assertThatThrownBy(() -> registry.open(IdentityType.FEISHU, setting, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB))
            .isInstanceOfSatisfying(BizException.class, ex -> {
                assertThat(ex.getMessageKey()).isEqualTo("common.field.required");
                MessageSourceResolvable fieldName = (MessageSourceResolvable) ex.getMessageArgs()[0];
                assertThat(fieldName.getCodes()).containsExactly("system.oauth.field.feishu.appSecret");
                assertThat(fieldName.getDefaultMessage()).isEqualTo("appSecret");
            });
    }

    @Test
    void clientIsReusedUntilConfigChanges() {
        SecretCipher cipher = mock(SecretCipher.class);
        when(cipher.decryptValues(Map.of("appSecret", "cipher"))).thenReturn(Map.of("appSecret", "secret"));
        StubDriver driver = new StubDriver("feishu");
        OAuthLoginRegistry registry = new OAuthLoginRegistry(List.of(driver), cipher);
        OAuthLoginSetting setting = setting("cli_1");

        OAuthLoginClient first = registry.client(IdentityType.FEISHU, setting, cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB);
        OAuthLoginClient again = registry.client(IdentityType.FEISHU, setting("cli_1"), cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB);
        OAuthLoginClient changed = registry.client(IdentityType.FEISHU, setting("cli_2"), cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB);

        assertThat(again).isSameAs(first);
        assertThat(changed).isNotSameAs(first);
        assertThat(driver.created.get()).isEqualTo(2);
        assertThat(driver.lastSecret).isEqualTo("secret");
    }

    private static OAuthLoginSetting setting(String appId) {
        return new OAuthLoginSetting(true, "https://admin.example.com/auth/callback/feishu", appId, null, "cipher");
    }

    /**
     * 要求 appId 和 appSecret 的测试驱动，记录创建客户端的次数
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    private static final class StubDriver implements OAuthLoginDriver {

        /**
         * 插件标识
         */
        private final String provider;

        /**
         * 已创建的客户端数量
         */
        private final AtomicInteger created = new AtomicInteger();

        /**
         * 最近一次创建时收到的应用密钥明文
         */
        private String lastSecret;

        private StubDriver(String provider) {
            this.provider = provider;
        }

        @Override
        public String provider() {
            return provider;
        }

        @Override
        public OAuthLoginClient create(OAuthLoginConfigDTO config) {
            config.requiredAppId();
            lastSecret = config.requiredAppSecret();
            created.incrementAndGet();
            return new OAuthLoginClient() {
                @Override
                public cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO authorize(String state, String redirectUri) {
                    return new cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO("https://example.com/authorize?state=" + state, null, null);
                }

                @Override
                public OAuthUserProfileDTO exchange(String code, String redirectUri) {
                    return new OAuthUserProfileDTO("subject", null, Map.of());
                }
            };
        }
    }
    @Test
    void wechatClientsAreCachedSeparatelyForAllThreeDevices() {
        SecretCipher cipher = mock(SecretCipher.class);
        when(cipher.decryptValues(Map.of("appSecret", "cipher"))).thenReturn(Map.of("appSecret", "secret"));
        StubDriver driver = new StubDriver("wechat");
        OAuthLoginRegistry registry = new OAuthLoginRegistry(List.of(driver), cipher);
        var web = cn.zclabs.panova.modules.system.api.enums.LoginDevice.WEB;
        var mobile = cn.zclabs.panova.modules.system.api.enums.LoginDevice.MOBILE_APP;
        var mini = cn.zclabs.panova.modules.system.api.enums.LoginDevice.MINI_PROGRAM;
        OAuthLoginClient first = registry.client(IdentityType.WECHAT, setting("web"), web);
        OAuthLoginClient app = registry.client(IdentityType.WECHAT, setting("mobile"), mobile);
        OAuthLoginClient miniClient = registry.client(IdentityType.WECHAT, setting("mini"), mini);
        assertThat(registry.client(IdentityType.WECHAT, setting("web"), web)).isSameAs(first);
        assertThat(registry.client(IdentityType.WECHAT, setting("mobile"), mobile)).isSameAs(app);
        assertThat(driver.created.get()).isEqualTo(3);
        assertThat(registry.client(IdentityType.WECHAT, setting("new-web"), web)).isNotSameAs(first);
        assertThat(registry.client(IdentityType.WECHAT, setting("mobile"), mobile)).isSameAs(app);
        assertThat(registry.client(IdentityType.WECHAT, setting("mini"), mini)).isSameAs(miniClient);
        assertThat(registry.client(IdentityType.WECHAT, setting("new-mini"), mini)).isNotSameAs(miniClient);
        assertThat(registry.client(IdentityType.WECHAT, setting("mobile"), mobile)).isSameAs(app);
    }

}
