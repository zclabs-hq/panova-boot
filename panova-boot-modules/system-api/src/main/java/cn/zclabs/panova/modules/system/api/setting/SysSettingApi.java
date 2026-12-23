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

package cn.zclabs.panova.modules.system.api.setting;

/**
 * 供业务模块读取已登记的平台设置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-19
 */
public interface SysSettingApi {

    /**
     * 返回合并默认值后的平台配置，类型必须与注册项一致
     *
     * @param key  注册的设置键
     * @param type 对应的设置类型
     * @param <T>  配置值类型
     * @return {@link T} 合并默认值后的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-19
     */
    <T extends Record> T getPlatformSetting(String key, Class<T> type);
}
