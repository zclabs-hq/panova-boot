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

package cn.zclabs.panova.modules.system.api.monitor.spi;

import cn.zclabs.panova.modules.system.api.monitor.dto.MonitorDependencyHealthDTO;

/**
 * 可选插件向系统监控上报依赖健康状态的 SPI
 * <p>
 * 核心模块 {@code system} 不直接依赖任何插件实现；插件按需实现本接口并注册为 Bean，
 * 系统监控按短缓存周期调用探测；插件未装配时不上报，监控页显示为未启用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public interface MonitorDependencyHealthProvider {

    /**
     * 执行一次轻量健康探测并返回结果，实现方不应向上抛出网络异常
     *
     * @return {@link MonitorDependencyHealthDTO} 依赖健康结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    MonitorDependencyHealthDTO checkHealth();
}
