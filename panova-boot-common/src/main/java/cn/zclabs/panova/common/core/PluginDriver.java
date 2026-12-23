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

package cn.zclabs.panova.common.core;

/**
 * 插件驱动公共接口，供系统启动时自动收集已注册的驱动插件标识
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
public interface PluginDriver {

    /**
     * 驱动提供方标识
     *
     * @return {@link String} 如 local、s3、smtp、wecom
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    String provider();

    /**
     * 完整插件标识，用于运行时能力清单登记
     *
     * @return {@link String} 如 file-storage-local、message-channel-smtp；提供方标识为空白时返回空串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    String pluginId();
}
