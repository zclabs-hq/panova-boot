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

package cn.zclabs.panova.plugins.log.storage.postgres;

import com.baomidou.mybatisplus.autoconfigure.MybatisPlusProperties;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusPropertiesCustomizer;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;

/**
 * 登记后只追加插件 XML，不覆盖全局 mapper 路径
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
class PluginLogMapperLocationsCustomizerTest {

    @Test
    void appendsPluginMapperWithoutReplacingGlobalPattern() {
        MybatisPlusPropertiesCustomizer customizer =
            new PostgresLogStorageAutoConfiguration().pluginLogMapperLocationsCustomizer();
        MybatisPlusProperties properties = new MybatisPlusProperties();
        properties.setMapperLocations(new String[]{"classpath*:mapper/**/*.xml"});
        customizer.customize(properties);
        assertArrayEquals(
            new String[]{"classpath*:mapper/**/*.xml", PostgresLogStorageAutoConfiguration.PLUGIN_MAPPER_LOCATION},
            properties.getMapperLocations());
        customizer.customize(properties);
        assertArrayEquals(
            new String[]{"classpath*:mapper/**/*.xml", PostgresLogStorageAutoConfiguration.PLUGIN_MAPPER_LOCATION},
            properties.getMapperLocations());
    }
}
