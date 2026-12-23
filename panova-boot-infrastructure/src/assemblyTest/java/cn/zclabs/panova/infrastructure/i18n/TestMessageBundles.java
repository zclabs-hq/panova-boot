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

package cn.zclabs.panova.infrastructure.i18n;

import org.springframework.core.io.support.PathMatchingResourcePatternResolver;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Properties;
import java.util.function.Predicate;

/**
 * 装配测试读取与运行时相同的资源包
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public final class TestMessageBundles {
    private TestMessageBundles() {
    }

    /**
     * 列出公共资源和当前模块的文案包
     *
     * @return {@code String[]} 装配后可用的资源包名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public static String[] basenames() {
        var names = new ArrayList<String>();
        names.add("i18n/messages");
        names.add("ValidationMessages");
        names.addAll(MessageSourceConfiguration.discoverModuleBasenames(new PathMatchingResourcePatternResolver()));
        return names.toArray(String[]::new);
    }

    /**
     * 逐个读取资源包并检查重复键
     *
     * @param english 是否读取英文文案
     * @return {@link Properties} 合并后的文案
     * @throws IOException 资源文件读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public static Properties messages(boolean english) throws IOException {
        return load(english, ignored -> true, "重复的文案键 ");
    }

    /**
     * 逐个读取公共与各模块的业务消息资源包（不含校验消息）并检查重复键
     *
     * @param english 是否读取英文文案
     * @return {@link Properties} 合并后的业务消息
     * @throws IOException 资源文件读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public static Properties businessMessages(boolean english) throws IOException {
        return load(english, name -> !"ValidationMessages".equals(name) && !name.endsWith("-validation-messages"),
            "重复的业务文案键 ");
    }

    /**
     * 逐个读取公共与各模块的校验消息资源包并检查重复键
     *
     * @param english 是否读取英文文案
     * @return {@link Properties} 合并后的校验消息
     * @throws IOException 资源文件读取失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    public static Properties validationMessages(boolean english) throws IOException {
        return load(english, name -> "ValidationMessages".equals(name) || name.endsWith("-validation-messages"),
            "重复的校验文案键 ");
    }

    private static Properties load(boolean english, Predicate<String> filter, String duplicatePrefix) throws IOException {
        var result = new Properties();
        String suffix = english ? "_en_US.properties" : ".properties";
        for (String name : basenames()) {
            if (!filter.test(name)) {
                continue;
            }
            String path = name + suffix;
            try (var stream = TestMessageBundles.class.getClassLoader().getResourceAsStream(path)) {
                if (stream == null) {
                    continue;
                }
                var part = new Properties();
                part.load(new InputStreamReader(stream, StandardCharsets.UTF_8));
                for (String key : part.stringPropertyNames()) {
                    if (result.put(key, part.getProperty(key)) != null) {
                        throw new IllegalStateException(duplicatePrefix + key);
                    }
                }
            }
        }
        return result;
    }
}
