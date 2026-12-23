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

package cn.zclabs.panova.plugins.job.scheduler.bridge.spi;

import cn.zclabs.panova.infrastructure.persistence.flyway.ModuleMigrationDescriptor;

/**
 * 任务调度桥接插件 Flyway 迁移描述，负责初始化告警模板与调度字典
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public class JobBridgeMigrationDescriptor implements ModuleMigrationDescriptor {

    /**
     * 模块标识
     */
    private static final String MODULE = "job_bridge";

    /**
     * 执行顺序
     */
    private static final int ORDER = 100;

    /**
     * 返回插件迁移模块标识
     *
     * @return {@link String} 模块标识 {@code job_bridge}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Override
    public String module() {
        return MODULE;
    }

    /**
     * 返回插件迁移执行顺序
     *
     * @return {@code int} 执行顺序值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Override
    public int order() {
        return ORDER;
    }
}
