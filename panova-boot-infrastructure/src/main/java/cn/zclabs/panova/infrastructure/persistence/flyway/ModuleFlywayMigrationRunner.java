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

import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.flywaydb.core.Flyway;
import org.flywaydb.core.api.MigrationVersion;
import org.flywaydb.core.api.callback.Callback;
import org.flywaydb.core.api.configuration.Configuration;
import org.flywaydb.core.api.migration.JavaMigration;
import org.flywaydb.core.api.output.MigrateResult;

import javax.sql.DataSource;
import java.util.*;
import java.util.regex.Pattern;

/**
 * 单数据源分模块 Flyway 迁移运行器
 * <p>
 * 核心模块的迁移记入 {@code flyway_schema_history}，随后在同一 {@link DataSource} 上
 * 依次执行已装配业务模块的迁移脚本，各模块维护独立的 {@code flyway_schema_history_<module>} 历史表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Slf4j
public class ModuleFlywayMigrationRunner {

    /**
     * 模块历史表名前缀
     */
    public static final String HISTORY_TABLE_PREFIX = "flyway_schema_history_";

    /**
     * 模块基线默认版本号
     */
    private static final MigrationVersion DEFAULT_BASELINE_VERSION = MigrationVersion.fromVersion("0");

    /**
     * 合法模块编码格式，限制为小写字母、数字和下划线，避免拼接历史表名与路径时出错
     */
    private static final Pattern MODULE_PATTERN = Pattern.compile("^[a-z][a-z0-9_]*$");

    /**
     * 按执行顺序和模块编码排序后的迁移描述列表
     */
    private final List<ModuleMigrationDescriptor> orderedDescriptors;

    /**
     * 校验并排序各可选模块的迁移描述
     *
     * @param descriptors 已装配的模块迁移描述集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public ModuleFlywayMigrationRunner(Collection<ModuleMigrationDescriptor> descriptors) {
        this.orderedDescriptors = prepareDescriptors(descriptors);
    }

    /**
     * 先迁移核心表，再用同一数据源依次迁移已装配的模块
     *
     * @param baseFlyway Spring Boot 为核心表配置的 Flyway 实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public void migrate(Flyway baseFlyway) {
        // 1. 迁移核心表，结果写入默认历史表
        Objects.requireNonNull(baseFlyway, "baseFlyway must not be null");
        MigrateResult baseResult = baseFlyway.migrate();
        log.info("核心 Flyway 迁移完成, historyTable={}, executed={}",
            baseFlyway.getConfiguration().getTable(), baseResult.migrationsExecuted);

        if (orderedDescriptors.isEmpty()) {
            return;
        }

        // 2. 按预先排好的顺序迁移各模块，共用数据源，每个模块单独记录迁移历史
        Configuration baseConfig = baseFlyway.getConfiguration();
        DataSource dataSource = Objects.requireNonNull(baseConfig.getDataSource(), "baseFlyway dataSource must not be null");
        for (ModuleMigrationDescriptor descriptor : orderedDescriptors) {
            migrateModule(baseConfig, dataSource, descriptor);
        }
    }

    /**
     * 返回按执行顺序排列的模块迁移描述列表
     *
     * @return {@link List} 已排序的模块迁移描述不可变列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public List<ModuleMigrationDescriptor> descriptors() {
        return orderedDescriptors;
    }

    /**
     * 在同一数据源上执行单个模块的独立 Flyway 迁移
     *
     * @param baseConfig 核心表的 Flyway 配置
     * @param dataSource 共享数据源
     * @param descriptor 模块迁移描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private void migrateModule(Configuration baseConfig, DataSource dataSource, ModuleMigrationDescriptor descriptor) {
        // 1. 确定模块历史表名，并读取配置中的基线版本
        String module = descriptor.module();
        String historyTable = HISTORY_TABLE_PREFIX + module;
        MigrationVersion baseline = Objects.requireNonNullElse(baseConfig.getBaselineVersion(), DEFAULT_BASELINE_VERSION);

        // 2. 只运行模块目录中的脚本，清除继承的回调和 Java 迁移，避免重复执行
        MigrateResult result = Flyway.configure(baseConfig.getClassLoader())
            .configuration(baseConfig)
            .dataSource(dataSource)
            .locations(descriptor.locations().toArray(String[]::new))
            .table(historyTable)
            .baselineOnMigrate(true)
            .baselineVersion(baseline)
            .validateOnMigrate(true)
            .callbacks(new Callback[0])
            .javaMigrations(new JavaMigration[0])
            .load()
            .migrate();
        log.info("扩展 Flyway 迁移完成, module={}, historyTable={}, executed={}",
            module, historyTable, result.migrationsExecuted);
    }

    /**
     * 校验模块编码不重复且脚本路径非空，再按顺序与模块编码排序
     *
     * @param descriptors 原始模块迁移描述集合
     * @return {@link List} 校验并排序后的不可变描述列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private List<ModuleMigrationDescriptor> prepareDescriptors(Collection<ModuleMigrationDescriptor> descriptors) {
        if (ObjectUtils.isEmpty(descriptors)) {
            return List.of();
        }

        // 1. 检查模块编码的格式和唯一性，脚本目录须非空且位于核心迁移目录之外
        Set<String> seenModules = new HashSet<>();
        for (ModuleMigrationDescriptor descriptor : descriptors) {
            Objects.requireNonNull(descriptor, "ModuleMigrationDescriptor must not be null");
            String module = descriptor.module();
            if (StringUtils.isBlank(module) || !MODULE_PATTERN.matcher(module).matches()) {
                throw new IllegalArgumentException("非法模块迁移编码: " + module);
            }
            if (!seenModules.add(module)) {
                throw new IllegalStateException("重复注册的模块 Flyway 迁移编码: " + module);
            }

            List<String> locations = descriptor.locations();
            if (ObjectUtils.isEmpty(locations) || locations.stream().anyMatch(StringUtils::isBlank)) {
                throw new IllegalArgumentException("模块迁移脚本路径不能为空: " + module);
            }
            for (String location : locations) {
                if (isBaseMigrationLocation(location)) {
                    throw new IllegalArgumentException(
                        "模块或插件的迁移脚本不能放在核心迁移目录 db/migration 下，请改用 db/module-migration/<module>: " + location);
                }
            }
        }

        // 2. 按声明的顺序值和模块编码字典序排列
        return descriptors.stream()
            .sorted(Comparator.comparingInt(ModuleMigrationDescriptor::order)
                .thenComparing(ModuleMigrationDescriptor::module))
            .toList();
    }

    /**
     * 判断路径是否位于 Flyway 递归扫描的核心迁移目录 {@code db/migration} 下
     *
     * @param location 待校验的 Flyway 迁移路径
     * @return {@code boolean} 路径为核心迁移目录或其子目录时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private static boolean isBaseMigrationLocation(String location) {
        String normalized = location.trim().replace('\\', '/');
        if (normalized.startsWith("classpath*:")) {
            normalized = normalized.substring("classpath*:".length());
        } else if (normalized.startsWith("classpath:")) {
            normalized = normalized.substring("classpath:".length());
        }
        while (normalized.startsWith("/")) {
            normalized = normalized.substring(1);
        }
        return "db/migration".equals(normalized) || normalized.startsWith("db/migration/");
    }
}
