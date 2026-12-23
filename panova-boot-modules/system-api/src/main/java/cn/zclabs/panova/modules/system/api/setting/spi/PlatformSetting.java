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

package cn.zclabs.panova.modules.system.api.setting.spi;

import org.apache.commons.lang3.StringUtils;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * 插件登记的平台设置，字段来自配置 record，统一由平台管理员维护
 *
 * @param key      数据库中的稳定设置键
 * @param type     值类型
 * @param defaults 首次安装使用的默认值
 * @param validate 保存前的业务校验
 * @param <T>      设置值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public record PlatformSetting<T extends Record>(String key, Class<T> type, T defaults, Consumer<T> validate) {

    /**
     * 启动时检查注册信息，避免错误定义写入数据库
     */
    public PlatformSetting {
        if (StringUtils.isBlank(key) || !type.isRecord() || !type.isInstance(defaults)) {
            throw new IllegalArgumentException("平台设置键不能为空，类型须为 record 且 defaults 须为该类型实例");
        }
        Objects.requireNonNull(validate);
    }
}
