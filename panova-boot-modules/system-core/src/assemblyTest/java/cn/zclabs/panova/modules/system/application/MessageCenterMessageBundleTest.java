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

package cn.zclabs.panova.modules.system.application;

import cn.zclabs.panova.bootstrap.ModuleSources;
import cn.zclabs.panova.common.enums.MessageChannel;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 消息中心文案测试：源码引用的 {@code message.*} 键和校验消息键在中英文资源里都存在
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
class MessageCenterMessageBundleTest {

    /** 源码中引用的消息键 */
    private static final Pattern KEY = Pattern.compile("\"(message\\.[a-z][a-z0-9.\\-]*[a-z0-9])\"");
    /** Bean Validation 消息键 */
    private static final Pattern VALIDATION_KEY = Pattern.compile("\\{(message\\.validation\\.[a-z0-9.\\-]+)}");
    /** 被扫描的源码根目录 */
    private static final Set<String> SOURCE_ROOTS = ModuleSources.roots().stream()
        .map(Path::toString).collect(java.util.stream.Collectors.toSet());

    @Test
    void everyReferencedMessageKeyExistsInBothLanguages() throws IOException {
        Properties zh = load("i18n/messages.properties");
        Properties en = load("i18n/messages_en_US.properties");
        Set<String> referenced = referencedKeys(KEY);
        referenced.removeIf(key -> key.startsWith("message.validation."));
        // 租户配额编码和消息键都可能以 message. 开头
        for (var quota : cn.zclabs.panova.modules.system.api.enums.TenantQuotaType.values()) {
            referenced.remove(quota.getCode());
        }
        for (MessageChannel channel : MessageChannel.values()) {
            referenced.add("message.channel.%s".formatted(channel.name()));
        }

        assertFalse(referenced.isEmpty());
        for (String key : referenced) {
            assertTrue(zh.containsKey(key), "missing in messages.properties: %s".formatted(key));
            assertTrue(en.containsKey(key), "missing in messages_en_US.properties: %s".formatted(key));
        }
    }

    @Test
    void everyValidationKeyExistsInBothLanguages() throws IOException {
        Properties zh = load("ValidationMessages.properties");
        Properties en = load("ValidationMessages_en_US.properties");
        Set<String> keys = referencedKeys(VALIDATION_KEY);

        assertFalse(keys.isEmpty());
        for (String key : keys) {
            assertTrue(zh.containsKey(key), "missing in ValidationMessages.properties: %s".formatted(key));
            assertTrue(en.containsKey(key), "missing in ValidationMessages_en_US.properties: %s".formatted(key));
        }
    }

    @Test
    void theTwoLanguagesDefineTheSameMessageKeys() throws IOException {
        for (String file : new String[]{"i18n/messages", "ValidationMessages"}) {
            Set<String> zh = messageKeys(load("%s.properties".formatted(file)));
            Set<String> en = messageKeys(load("%s_en_US.properties".formatted(file)));
            assertEquals(zh, en, "message.* keys differ between languages in %s".formatted(file));
        }
    }

    private Set<String> messageKeys(Properties properties) {
        Set<String> keys = new TreeSet<>();
        for (String key : properties.stringPropertyNames()) {
            if (key.startsWith("message.")) {
                keys.add(key);
            }
        }
        return keys;
    }

    private Set<String> referencedKeys(Pattern pattern) throws IOException {
        Set<String> keys = new TreeSet<>();
        for (String root : SOURCE_ROOTS) {
            Path dir = Path.of(root);
            if (!Files.isDirectory(dir)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(dir)) {
                for (Path file : files.filter(path -> path.toString().contains("/src/main/java/") && path.toString().endsWith(".java")).toList()) {
                    Matcher matcher = pattern.matcher(Files.readString(file));
                    while (matcher.find()) {
                        keys.add(matcher.group(1));
                    }
                }
            }
        }
        return keys;
    }

    private Properties load(String resource) throws IOException {
        if (resource.startsWith("i18n/")) {
            return cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.messages(resource.endsWith("_en_US.properties"));
        }
        if (resource.startsWith("ValidationMessages")) {
            return cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.validationMessages(resource.endsWith("_en_US.properties"));
        }
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertTrue(in != null, "resource not found: %s".formatted(resource));
            Properties properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return properties;
        }
    }
}
