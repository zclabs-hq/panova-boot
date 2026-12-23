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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.CollectionUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;

import java.util.Map;

/**
 * 驱动读取的存储配置，空白值视为未填写；格式错误统一转为可展示的业务异常
 *
 * @param values 已解密的配置键值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record FileStorageConfigDTO(Map<String, String> values) {

    /**
     * 复制配置，避免调用方后续修改影响已创建的实例
     */
    public FileStorageConfigDTO {
        values = CollectionUtils.copyMap(values);
    }

    /**
     * 读取可选文本
     *
     * @param key 配置键
     * @return {@link String} 去除首尾空白后的值，未填写时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public String text(String key) {
        return StringUtils.trimToNull(values.get(key));
    }

    /**
     * 读取必填文本
     *
     * @param key 配置键
     * @return {@link String} 去除首尾空白后的值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public String required(String key) {
        String value = text(key);
        if (value == null) {
            throw missing(key);
        }
        return value;
    }

    /**
     * 读取布尔值，只接受 true 或 false
     *
     * @param key          配置键
     * @param defaultValue 未填写时的值
     * @return {@code boolean} 配置值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public boolean bool(String key, boolean defaultValue) {
        String value = text(key);
        if (value == null) {
            return defaultValue;
        }
        if (!"true".equalsIgnoreCase(value) && !"false".equalsIgnoreCase(value)) {
            throw invalid(key);
        }
        return Boolean.parseBoolean(value);
    }

    /**
     * 必填配置项未填写
     *
     * @param key 配置键
     * @return {@link BizException} 可展示给管理员的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static BizException missing(String key) {
        return BizException.i18n("common.field.required", key);
    }

    /**
     * 配置项格式不正确
     *
     * @param key 配置键
     * @return {@link BizException} 可展示给管理员的异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public static BizException invalid(String key) {
        return BizException.i18n("common.field.invalid", key);
    }

    /**
     * 屏蔽配置内容，避免密钥进入日志
     *
     * @return {@link String} 只包含配置键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public @NonNull String toString() {
        return "FileStorageConfigDTO%s".formatted(values.keySet());
    }
}
