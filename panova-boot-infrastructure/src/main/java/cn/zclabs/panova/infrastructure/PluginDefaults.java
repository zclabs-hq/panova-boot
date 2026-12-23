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

package cn.zclabs.panova.infrastructure;

import org.springframework.boot.EnvironmentPostProcessor;
import org.springframework.boot.SpringApplication;
import org.springframework.core.env.ConfigurableEnvironment;
import org.springframework.core.env.PropertiesPropertySource;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.Properties;

/**
 * 在自动配置判断前加载各插件随包携带的开关，显式配置和环境变量优先
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public final class PluginDefaults implements EnvironmentPostProcessor {

    @Override
    public void postProcessEnvironment(ConfigurableEnvironment environment, SpringApplication application) {
        Properties defaults = new Properties();
        try {
            var resources = application.getClassLoader().getResources("META-INF/panova/plugin-defaults.properties");
            while (resources.hasMoreElements()) {
                Properties plugin = new Properties();
                try (var stream = resources.nextElement().openStream()) {
                    plugin.load(stream);
                }
                for (String key : plugin.stringPropertyNames()) {
                    if (!key.startsWith("panova.plugins.") || defaults.put(key, plugin.getProperty(key)) != null) {
                        throw new IllegalStateException("插件默认配置键必须以 panova.plugins. 开头且不能重复：" + key);
                    }
                }
            }
        } catch (IOException ex) {
            throw new UncheckedIOException("无法读取插件默认配置", ex);
        }
        environment.getPropertySources().addLast(new PropertiesPropertySource("panovaPluginDefaults", defaults));
    }
}
