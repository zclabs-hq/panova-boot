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

package cn.zclabs.panova.infrastructure.security.secret;

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.security.SecurityProperties;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 密钥配置加解密测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
class SecretCipherTest {

    /** 测试用主密钥 */
    private static final String SECRET_KEY = "test-secret-key-0123456789-abcdefghij";

    @Test
    void roundTripUsesRandomIvAndHidesThePlainText() {
        var cipher = cipher(SECRET_KEY);

        String first = cipher.encrypt("access-secret");
        String second = cipher.encrypt("access-secret");

        assertThat(cipher.available()).isTrue();
        assertThat(first).startsWith("v1:").isNotEqualTo(second).doesNotContain("access-secret");
        assertThat(cipher.decrypt(first)).isEqualTo("access-secret");
        assertThat(cipher.decrypt(second)).isEqualTo("access-secret");
    }

    @Test
    void anotherKeyOrTamperedCipherTextCannotDecrypt() {
        String encrypted = cipher(SECRET_KEY).encrypt("access-secret");
        var other = cipher("another-secret-key-0123456789-abcdefg");
        // 在字节层面翻转认证标签的最后一位；直接改 Base64 字符可能只改到填充位，解码后字节不变
        byte[] payload = Base64.getDecoder().decode(encrypted.substring("v1:".length()));
        payload[payload.length - 1] ^= 1;
        String tampered = "v1:%s".formatted(Base64.getEncoder().encodeToString(payload));

        assertThatThrownBy(() -> other.decrypt(encrypted)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher(SECRET_KEY).decrypt(tampered))
            .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> cipher(SECRET_KEY).decrypt("plain"))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void missingKeyIsUnavailableAndShortKeyIsRejected() {
        var missing = cipher(null);

        assertThat(missing.available()).isFalse();
        assertThatThrownBy(() -> missing.encrypt("x")).isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("common.secret.unavailable");
        assertThat(missing.decryptValues(Map.of())).isEmpty();
        assertThatThrownBy(() -> cipher("short")).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void valuesAreDecryptedInKeyOrderAndFailAsAWholeWhenAnyValueIsInvalid() {
        var cipher = cipher(SECRET_KEY);
        Map<String, String> encrypted = new LinkedHashMap<>();
        encrypted.put("secretKey", cipher.encrypt("s"));
        encrypted.put("accessKey", cipher.encrypt("a"));

        Map<String, String> plain = cipher.decryptValues(encrypted);

        assertThat(List.copyOf(plain.keySet())).containsExactly("secretKey", "accessKey");
        assertThat(plain).containsEntry("secretKey", "s").containsEntry("accessKey", "a");
        assertThatThrownBy(() -> cipher("another-secret-key-0123456789-abcdefg").decryptValues(encrypted))
            .isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("common.secret.invalid");
    }

    @Test
    void mergeKeepsBlankSecretsDropsClearedOnesAndEncryptsNewValues() {
        var cipher = cipher(SECRET_KEY);
        Map<String, String> stored = Map.of("accessKey", cipher.encrypt("old-a"), "secretKey", cipher.encrypt("old-s"));
        Map<String, String> submitted = new LinkedHashMap<>();
        submitted.put("endpoint", " https://s3.local ");
        submitted.put("accessKey", "");
        submitted.put("token", "new-t");

        SecretFormValues merged = cipher.merge(List.of("endpoint", "accessKey", "secretKey", "token"),
            Set.of("accessKey", "secretKey", "token"), submitted, stored, List.of("secretKey"), true);

        assertThat(merged.plain()).containsExactly(Map.entry("endpoint", "https://s3.local"));
        assertThat(List.copyOf(merged.encrypted().keySet())).containsExactly("accessKey", "token");
        assertThat(merged.encrypted()).containsEntry("accessKey", stored.get("accessKey"));
        assertThat(cipher.decrypt(merged.encrypted().get("token"))).isEqualTo("new-t");
        assertThat(merged.values()).containsExactly(Map.entry("endpoint", "https://s3.local"),
            Map.entry("accessKey", "old-a"), Map.entry("token", "new-t"));

        SecretFormValues probe = cipher.merge(List.of("token"), Set.of("token"), Map.of("token", "t"),
            Map.of(), null, false);
        assertThat(probe.encrypted()).isEmpty();
        assertThat(probe.values()).containsEntry("token", "t");
    }

    @Test
    void springCreatesTheCipherFromApplicationProperties() {
        new ApplicationContextRunner()
            .withUserConfiguration(PropertiesConfiguration.class, SecretCipher.class)
            .withPropertyValues("panova.security.secret-key=%s".formatted(SECRET_KEY))
            .run(context -> {
                assertThat(context).hasNotFailed();
                SecretCipher cipher = context.getBean(SecretCipher.class);
                assertThat(cipher.decrypt(cipher.encrypt("access-secret"))).isEqualTo("access-secret");
            });
    }

    private static SecretCipher cipher(String secretKey) {
        var properties = new SecurityProperties();
        properties.setSecretKey(secretKey);
        return new SecretCipher(properties);
    }

    /**
     * 只注册应用配置，验证组件按 Spring 构造器注入创建
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(SecurityProperties.class)
    static class PropertiesConfiguration {
    }
}
