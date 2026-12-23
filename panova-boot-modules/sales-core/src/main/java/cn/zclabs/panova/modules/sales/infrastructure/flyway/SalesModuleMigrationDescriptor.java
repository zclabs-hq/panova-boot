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

package cn.zclabs.panova.modules.sales.infrastructure.flyway;

import cn.zclabs.panova.infrastructure.persistence.flyway.ModuleMigrationDescriptor;
import org.springframework.stereotype.Component;

/**
 * 销售订单模块 Flyway 迁移描述
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Component
public class SalesModuleMigrationDescriptor implements ModuleMigrationDescriptor {

    /**
     * 模块标识
     */
    private static final String MODULE = "sales";

    /**
     * 执行顺序
     */
    private static final int ORDER = 400;

    @Override
    public String module() {
        return MODULE;
    }

    @Override
    public int order() {
        return ORDER;
    }
}
