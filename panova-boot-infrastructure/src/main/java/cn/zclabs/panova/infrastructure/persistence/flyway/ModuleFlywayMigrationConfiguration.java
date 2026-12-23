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

package cn.zclabs.panova.infrastructure.persistence.flyway;

import org.flywaydb.core.Flyway;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 分模块 Flyway 迁移自动配置，扩展 Spring Boot 默认的 {@link FlywayMigrationStrategy}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Configuration(proxyBeanMethods = false)
@ConditionalOnClass({Flyway.class, FlywayMigrationStrategy.class})
public class ModuleFlywayMigrationConfiguration {

    /**
     * 创建模块迁移运行器
     *
     * @param descriptors 当前容器内装配的可选模块迁移描述
     * @return {@link ModuleFlywayMigrationRunner} 模块迁移运行器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    public ModuleFlywayMigrationRunner moduleFlywayMigrationRunner(ObjectProvider<ModuleMigrationDescriptor> descriptors) {
        return new ModuleFlywayMigrationRunner(descriptors.orderedStream().toList());
    }

    /**
     * 先迁移核心表，再依次迁移已装配的业务模块
     *
     * @param runner 模块迁移运行器
     * @return {@link FlywayMigrationStrategy} Flyway 迁移策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    @Bean
    @ConditionalOnMissingBean(FlywayMigrationStrategy.class)
    public FlywayMigrationStrategy moduleFlywayMigrationStrategy(ModuleFlywayMigrationRunner runner) {
        return runner::migrate;
    }
}
