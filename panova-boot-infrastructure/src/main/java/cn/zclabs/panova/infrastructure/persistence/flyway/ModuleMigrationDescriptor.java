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

import java.util.List;

/**
 * 可选业务模块的 Flyway 迁移描述
 * <p>
 * 业务模块注册该接口 Bean 后，{@link ModuleFlywayMigrationRunner} 会在同一个数据源上
 * 按模块路径执行迁移脚本，并记录到各自独立的 Flyway 历史表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public interface ModuleMigrationDescriptor {

    /**
     * 模块迁移目录的默认前缀，位于 {@code classpath:db/migration} 之外，避免 Flyway 重复扫描
     */
    String DEFAULT_LOCATION_PREFIX = "classpath:db/module-migration/";

    /**
     * 返回模块标识，仅允许小写字母、数字与下划线，例如 {@code job_bridge}、{@code workflow}
     *
     * @return {@link String} 模块编码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    String module();

    /**
     * 返回模块迁移执行顺序，数值越小越先执行
     *
     * @return {@code int} 顺序值，默认为 {@code 0}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    default int order() {
        return 0;
    }

    /**
     * 返回该模块的 Flyway 迁移路径集合，默认返回 {@code classpath:db/module-migration/<module>}
     *
     * @return {@link List} Flyway 迁移脚本位置列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    default List<String> locations() {
        return List.of(DEFAULT_LOCATION_PREFIX + module());
    }
}
