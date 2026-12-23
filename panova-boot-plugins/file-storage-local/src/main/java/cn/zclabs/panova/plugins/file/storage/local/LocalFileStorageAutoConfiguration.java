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

package cn.zclabs.panova.plugins.file.storage.local;

import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;

import java.nio.file.Path;

/**
 * 仅在 Local 插件启用时注册本地目录驱动
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "panova.plugins.file-storage-local", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(LocalFileStorageProperties.class)
public class LocalFileStorageAutoConfiguration {

    /**
     * 本地目录驱动
     *
     * @param properties 插件配置
     * @return {@link FileStorageDriver} 本地目录驱动
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Bean
    FileStorageDriver localFileStorageDriver(LocalFileStorageProperties properties) {
        return new LocalFileStorageDriver(Path.of(properties.getRootPath()));
    }
}
