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

package cn.zclabs.panova.bootstrap.i18n;

import cn.zclabs.panova.bootstrap.ModuleSources;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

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
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

/**
 * 检查业务提示的 key 是否在源码中被完整引用，或已登记在对照表中
 * <p>
 * IDE 能识别参数带 {@code @PropertyKey} 的调用，但可能将运行时拼接、种子数据、注解属性或变量传递的 key 误报为未使用
 * 对照表补充这些引用，避免误删仍在使用的词条，新增此类用法时同步登记
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class I18nKeyReferenceTest {

    /**
     * 源码和配置中的完整 key，覆盖字符串字面量和校验注解的花括号写法
     */
    private static final Pattern KEY_LITERAL = Pattern.compile("[\"'{]([\\w.-]+)[\"'}]");

    /**
     * 业务消息入口中的字面量 key，须能被业务资源包找到
     */
    private static final Pattern BUSINESS_MESSAGE_KEY = Pattern.compile(
        "(?:BizException\\.i18n|I18nUtils\\.(?:getMessage|getLogMessage)|MessageSendResultDTO\\.(?:failed|retryable))\\(\\s*(?:ResultCode\\.\\w+\\s*,\\s*)?\"([\\w.-]+)\"");

    /**
     * 业务消息入口中的两分支三元表达式 key
     */
    private static final Pattern BUSINESS_TERNARY_KEY = Pattern.compile(
        "(?:BizException\\.i18n|I18nUtils\\.(?:getMessage|getLogMessage)|MessageSendResultDTO\\.(?:failed|retryable))\\(\\s*(?:ResultCode\\.\\w+\\s*,\\s*)?[^;,)]*\\?\\s*\"([\\w.-]+)\"\\s*:\\s*\"([\\w.-]+)\"");

    /**
     * 校验注解中的消息 key；运行时从合并消息源读取，本测试仅检查校验资源包
     */
    private static final Pattern VALIDATION_MESSAGE_KEY = Pattern.compile("message\\s*=\\s*\"\\{([\\w.-]+)}\"");

    /**
     * 可能引用 key 的文件类型，种子数据里的编号变量名称也是 key
     */
    private static final Set<String> SOURCE_SUFFIXES = Set.of(".java", ".sql", ".yml", ".yaml", ".xml", ".json");

    /**
     * 注释行的开头，只出现在注释里的 key 不算引用
     */
    private static final List<String> COMMENT_PREFIXES = List.of("*", "//", "/*", "--");

    /**
     * 生产代码所在目录，路径相对 bootstrap 模块
     */
    private static final List<Path> SOURCE_ROOTS = ModuleSources.roots(Path.of("../panova-boot-infrastructure"), Path.of("../panova-boot-common"), Path.of("../panova-boot-bootstrap"));

    @Test
    void businessErrorsUseMessageKeysAndDoNotExposeRawExceptions() throws IOException {
        Pattern raw = Pattern.compile(
            "(?:BizException\\.i18n|MessageSendResultDTO\\.(?:failed|retryable)|R\\.fail)\\(\\s*"
                + "(?:ResultCode\\.\\w+\\s*,\\s*)?(\"[^\"]*[\\p{IsHan} ][^\"]*\"|[^;]*?\\b\\w+\\.getMessage\\(\\))");
        assertEquals(Set.of(), sourceKeys(raw), "业务提示应使用消息键，不能直接返回异常原文");
    }

    @Test
    void everyRegisteredKeyExistsInBothBundles() throws IOException {
        Set<String> zh = loadAllBusinessKeys(false);
        Set<String> en = loadAllBusinessKeys(true);

        Set<String> missing = new TreeSet<>(registeredKeys());
        missing.removeIf(key -> zh.contains(key) && en.contains(key));

        assertEquals(Set.of(), missing, "登记在对照表但语言文件里没有");
    }

    @Test
    void everyBundleKeyIsReferencedOrRegistered() throws IOException {
        Set<String> unreferenced = new TreeSet<>(loadAllBusinessKeys(false));
        unreferenced.removeAll(sourceLiterals());
        unreferenced.removeAll(registeredKeys());

        assertEquals(Set.of(), unreferenced, "没有引用：无用就删除，运行时拼接就登记到对照表");
    }

    @Test
    void everyValidationBundleKeyIsReferenced() throws IOException {
        Set<String> unreferenced = new TreeSet<>(loadAllValidationKeys(false));
        unreferenced.removeAll(sourceLiterals());

        assertEquals(Set.of(), unreferenced, "校验词条没有生产代码引用");
    }

    @Test
    void everyBusinessMessageKeyExistsInBusinessBundles() throws IOException {
        Set<String> keys = sourceKeys(BUSINESS_MESSAGE_KEY);
        keys.addAll(sourceKeys(BUSINESS_TERNARY_KEY));

        Set<String> missingZh = new TreeSet<>(keys);
        missingZh.removeAll(loadAllBusinessKeys(false));
        Set<String> missingEn = new TreeSet<>(keys);
        missingEn.removeAll(loadAllBusinessKeys(true));

        assertEquals(Set.of(), missingZh, "业务消息入口引用了中文业务资源包中不存在的 key");
        assertEquals(Set.of(), missingEn, "业务消息入口引用了英文业务资源包中不存在的 key");
    }

    @Test
    void everyValidationMessageKeyExistsInConfiguredBundles() throws IOException {
        Set<String> keys = sourceKeys(VALIDATION_MESSAGE_KEY);
        Set<String> missingZh = new TreeSet<>(keys);
        missingZh.removeAll(loadAllValidationKeys(false));
        Set<String> missingEn = new TreeSet<>(keys);
        missingEn.removeAll(loadAllValidationKeys(true));

        assertEquals(Set.of(), missingZh, "校验注解引用了中文校验资源中不存在的 key");
        assertEquals(Set.of(), missingEn, "校验注解引用了英文校验资源中不存在的 key");
    }

    private Set<String> loadAllValidationKeys(boolean english) throws IOException {
        String resource = english ? "ValidationMessages_en_US.properties" : "ValidationMessages.properties";
        Set<String> keys = new TreeSet<>(load(resource).stringPropertyNames());
        collectBundleKeys(Path.of("src", "main", "resources", resource), keys);
        return keys;
    }

    private Set<String> loadAllBusinessKeys(boolean english) throws IOException {
        String fileName = english ? "messages_en_US.properties" : "messages.properties";
        Set<String> keys = new TreeSet<>(load("i18n/" + fileName).stringPropertyNames());
        collectBundleKeys(Path.of("src", "main", "resources", "i18n", fileName), keys);
        return keys;
    }

    private void collectBundleKeys(Path relativePath, Set<String> keys) throws IOException {
        for (Path subRoot : SOURCE_ROOTS) {
            if (!Files.exists(subRoot)) {
                continue;
            }
            try (Stream<Path> walk = Files.walk(subRoot)) {
                List<Path> files = walk
                    .filter(Files::isRegularFile)
                    .filter(path -> path.endsWith(relativePath))
                    .toList();
                for (Path file : files) {
                    Properties props = new Properties();
                    try (var reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
                        props.load(reader);
                    }
                    keys.addAll(props.stringPropertyNames());
                }
            }
        }
    }

    /**
     * 对照表里的全部 key
     *
     * @return {@link Set} 登记的 key
     * @throws IOException 读取资源失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static Set<String> registeredKeys() throws IOException {
        Set<String> keys = new TreeSet<>();
        var scanner = new PathMatchingResourcePatternResolver();
        for (var file : scanner.getResources("classpath*:META-INF/panova/*-message-keys.txt")) {
            try (var reader = new java.io.BufferedReader(new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8))) {
                reader.lines().filter(line -> !line.isBlank()).forEach(keys::add);
            }
        }
        return keys;
    }

    /**
     * 扫描生产代码和配置，收集写成完整字面量的 key
     *
     * @return {@link Set} 字面量
     * @throws IOException 读取源码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static Set<String> sourceLiterals() throws IOException {
        return sourceKeys(KEY_LITERAL);
    }

    /**
     * 按引用格式收集生产源码中的消息 key
     *
     * @param pattern 引用格式
     * @return {@link Set} 消息 key
     * @throws IOException 读取源码失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static Set<String> sourceKeys(Pattern pattern) throws IOException {
        Set<String> literals = new TreeSet<>();
        for (Path root : SOURCE_ROOTS) {
            if (!Files.exists(root)) {
                continue;
            }
            try (Stream<Path> files = Files.walk(root)) {
                List<Path> sources = files.filter(I18nKeyReferenceTest::isProductionSource).toList();
                for (Path source : sources) {
                    String content = Files.readAllLines(source).stream()
                        .filter(line -> COMMENT_PREFIXES.stream().noneMatch(line.stripLeading()::startsWith))
                        .collect(Collectors.joining("\n"));
                    collect(pattern.matcher(content), literals);
                }
            }
        }
        return literals;
    }

    /**
     * 判断路径是否为生产代码或配置文件
     *
     * @param path 文件路径
     * @return {@code true} 需要扫描
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static boolean isProductionSource(Path path) {
        String name = path.toString();
        return name.contains("/src/main/") && Files.isRegularFile(path) && SOURCE_SUFFIXES.stream().anyMatch(name::endsWith);
    }

    /**
     * 收集匹配到的字面量
     *
     * @param matcher  源码匹配器
     * @param literals 收集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static void collect(Matcher matcher, Set<String> literals) {
        while (matcher.find()) {
            for (int i = 1; i <= matcher.groupCount(); i++) {
                String value = matcher.group(i);
                if (value != null) {
                    literals.add(value);
                }
            }
        }
    }

    /**
     * 按 UTF-8 读取类路径上的资源文件
     *
     * @param resource 资源路径
     * @return {@link Properties} 资源内容
     * @throws IOException 读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private Properties load(String resource) throws IOException {
        try (InputStream in = getClass().getClassLoader().getResourceAsStream(resource)) {
            assertNotNull(in, "resource not found: %s".formatted(resource));
            Properties properties = new Properties();
            properties.load(new InputStreamReader(in, StandardCharsets.UTF_8));
            return properties;
        }
    }
}
