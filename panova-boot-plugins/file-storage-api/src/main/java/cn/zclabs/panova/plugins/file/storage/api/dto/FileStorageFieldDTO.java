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

package cn.zclabs.panova.plugins.file.storage.api.dto;

import cn.zclabs.panova.plugins.file.storage.api.enums.FileStorageFieldType;

/**
 * 存储驱动的一个配置项；显示名称由前端按 provider 和 key 翻译
 *
 * @param key          配置键
 * @param type         取值类型
 * @param required     是否必填
 * @param secret       是否密钥；密钥加密保存，接口只写不读
 * @param defaultValue 新建时的默认值，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record FileStorageFieldDTO(String key, FileStorageFieldType type, boolean required, boolean secret,
                                  String defaultValue) {

    /**
     * 普通配置项
     *
     * @param key          配置键
     * @param type         取值类型
     * @param required     是否必填
     * @param defaultValue 默认值，可为空
     * @return {@link FileStorageFieldDTO} 非密钥配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static FileStorageFieldDTO of(String key, FileStorageFieldType type, boolean required, String defaultValue) {
        return new FileStorageFieldDTO(key, type, required, false, defaultValue);
    }

    /**
     * 密钥配置项
     *
     * @param key      配置键
     * @param required 是否必填
     * @return {@link FileStorageFieldDTO} 密钥配置项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static FileStorageFieldDTO secret(String key, boolean required) {
        return new FileStorageFieldDTO(key, FileStorageFieldType.TEXT, required, true, null);
    }
}
