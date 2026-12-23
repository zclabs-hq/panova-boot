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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.bootstrap.ModuleSources;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Properties;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 操作日志的内容 key 必须同时存在于中英文资源中，缺失时日志只能保存 key 本身
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class OperationLogMessageBundleTest {

    /**
     * 链式写法最后一步传入的内容 key，覆盖直接字面量和两分支三元表达式
     */
    private static final Pattern RECORD_KEY = Pattern.compile("\\.record\\(\\s*\"([\\w.-]+)\"");

    /**
     * 链式写法最后一步传入的两分支三元表达式 key
     */
    private static final Pattern RECORD_TERNARY_KEY = Pattern.compile(
        "\\.record\\([^;,)]*\\?\\s*\"([\\w.-]+)\"\\s*:\\s*\"([\\w.-]+)\"");

    /**
     * 任务处理器通过 {@code submitLogKey()}、{@code finishLogKey()} 返回的内容 key
     */
    private static final Pattern HANDLER_KEY = Pattern.compile("LogKey\\(\\)\\s*\\{\\s*return\\s+\"([^\"]+)\"");

    /**
     * 写操作日志的生产代码所在目录，路径相对 bootstrap 模块
     */
    private static final List<Path> SOURCE_ROOTS = ModuleSources.roots(Path.of("../panova-boot-infrastructure"));

    @Test
    void everyRecordedKeyExistsInBothBundles() throws IOException {
        Properties zh = load("i18n/messages.properties");
        Properties en = load("i18n/messages_en_US.properties");
        Set<String> keys = recordedKeys();

        assertFalse(keys.isEmpty());
        for (String key : keys) {
            assertTrue(zh.containsKey(key), "missing in messages.properties: %s".formatted(key));
            assertTrue(en.containsKey(key), "missing in messages_en_US.properties: %s".formatted(key));
        }
    }

    /**
     * 扫描生产代码中写入操作日志的内容 key
     *
     * @return {@link Set} 内容 key
     * @throws IOException 读取源码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private Set<String> recordedKeys() throws IOException {
        Set<String> keys = new TreeSet<>();
        for (Path root : SOURCE_ROOTS) {
            try (Stream<Path> files = Files.walk(root)) {
                List<Path> sources = files.filter(path -> path.toString().endsWith(".java"))
                    .filter(path -> path.toString().contains("/src/main/java/"))
                    .toList();
                for (Path source : sources) {
                    String text = Files.readString(source);
                    collect(RECORD_KEY.matcher(text), keys);
                    Matcher ternary = RECORD_TERNARY_KEY.matcher(text);
                    while (ternary.find()) {
                        keys.add(ternary.group(1));
                        keys.add(ternary.group(2));
                    }
                    collect(HANDLER_KEY.matcher(text), keys);
                }
            }
        }
        return keys;
    }

    /**
     * 收集匹配到的 key
     *
     * @param matcher 源码匹配器
     * @param keys 收集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private static void collect(Matcher matcher, Set<String> keys) {
        while (matcher.find()) {
            keys.add(matcher.group(1));
        }
    }

    /**
     * 按 UTF-8 读取类路径上的资源文件
     *
     * @param resource 资源路径
     * @return {@link Properties} 资源内容
     * @throws IOException 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    private Properties load(String resource) throws IOException {
        if (resource.startsWith("i18n/")) {
            return cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.messages(resource.endsWith("_en_US.properties"));
        }
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "resource not found: %s".formatted(resource));
            Properties properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return properties;
        }
    }
}
