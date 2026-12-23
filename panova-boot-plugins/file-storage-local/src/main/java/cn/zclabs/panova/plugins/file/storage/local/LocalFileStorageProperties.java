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

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 本地存储插件配置；实例在存储配置中维护，只能使用本根目录下的子目录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Getter
@Setter
@ConfigurationProperties(prefix = "panova.plugins.file-storage-local")
public class LocalFileStorageProperties {

    /**
     * 本地存储根目录，相对于应用工作目录解析；管理界面不能修改，避免写入任意目录
     */
    private String rootPath = "./panova-data/files";
}
