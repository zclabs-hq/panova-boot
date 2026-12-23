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

package cn.zclabs.panova.plugins.log.storage.postgres;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTrackingTableCatalog;
import cn.zclabs.panova.infrastructure.persistence.mybatis.MapperLocationUtils;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionManager;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.PostgresLogStorage;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.*;
import cn.zclabs.panova.plugins.log.storage.postgres.schedule.LogPartitionCleanupJob;
import cn.zclabs.panova.plugins.log.storage.postgres.schedule.LogPartitionCreationJob;
import cn.zclabs.panova.plugins.log.storage.postgres.startup.ChangeTrackingTriggerChecker;
import cn.zclabs.panova.plugins.log.storage.postgres.startup.LogPartitionInitializer;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusAutoConfiguration;
import com.baomidou.mybatisplus.autoconfigure.MybatisPlusPropertiesCustomizer;
import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.transaction.PlatformTransactionManager;

import javax.sql.DataSource;

/**
 * 插件启用时装配 PostgreSQL 日志存储、分区任务和启动检查
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@AutoConfiguration(before = MybatisPlusAutoConfiguration.class)
@ConditionalOnProperty(prefix = "panova.plugins.log-storage-postgres", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(PostgresLogStorageProperties.class)
@MapperScan("cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper")
public class PostgresLogStorageAutoConfiguration {

    /**
     * 插件 Mapper XML，避开全局 mapper 通配路径
     */
    public static final String PLUGIN_MAPPER_LOCATION = "classpath*:plugin-mapper/log/*.xml";

    /**
     * 把插件 XML 追加到 MyBatis-Plus {@code mapper-locations}，不复制 SqlSessionFactory
     *
     * @return {@link MybatisPlusPropertiesCustomizer} 位置追加器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public MybatisPlusPropertiesCustomizer pluginLogMapperLocationsCustomizer() {
        return MapperLocationUtils.appendLocation(PLUGIN_MAPPER_LOCATION);
    }

    /**
     * 日志存储，写入操作、接口、异常、登录四类日志，读取这四类日志和数据变更
     *
     * @param logOperationMapper  操作日志表
     * @param logDataChangeMapper 数据变更表
     * @param logApiMapper        接口日志表
     * @param logExceptionMapper  异常日志表
     * @param logLoginMapper      登录日志表
     * @param transactionManager  批量写入的独立事务
     * @return {@link LogStorage} 日志存储
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public LogStorage postgresLogStorage(LogOperationMapper logOperationMapper,
                                         LogDataChangeMapper logDataChangeMapper, LogApiMapper logApiMapper,
                                         LogExceptionMapper logExceptionMapper, LogLoginMapper logLoginMapper,
                                         PlatformTransactionManager transactionManager) {
        return new PostgresLogStorage(logOperationMapper, logDataChangeMapper, logApiMapper, logExceptionMapper,
            logLoginMapper, transactionManager);
    }

    /**
     * 分区管理
     *
     * @param jdbcClient         JDBC
     * @param transactionManager 事务
     * @return {@link LogPartitionManager} 管理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public LogPartitionManager logPartitionManager(JdbcClient jdbcClient, PlatformTransactionManager transactionManager) {
        return new LogPartitionManager(jdbcClient, transactionManager);
    }

    /**
     * 分区补建任务
     *
     * @param properties          插件配置
     * @param logPartitionManager 分区管理
     * @return {@link LogPartitionCreationJob} 任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public LogPartitionCreationJob logPartitionCreationJob(PostgresLogStorageProperties properties,
                                                           LogPartitionManager logPartitionManager) {
        return new LogPartitionCreationJob(properties, logPartitionManager);
    }

    /**
     * 分区清理任务
     *
     * @param logPartitionManager 分区管理
     * @param properties          插件配置
     * @return {@link LogPartitionCleanupJob} 任务
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public LogPartitionCleanupJob logPartitionCleanupJob(LogPartitionManager logPartitionManager,
                                                         PostgresLogStorageProperties properties) {
        return new LogPartitionCleanupJob(logPartitionManager, properties);
    }

    /**
     * 启动时补建缺少的分区
     *
     * @param logPartitionCreationJob 补建任务
     * @return {@link LogPartitionInitializer} 初始化器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public LogPartitionInitializer logPartitionInitializer(LogPartitionCreationJob logPartitionCreationJob) {
        return new LogPartitionInitializer(logPartitionCreationJob);
    }

    /**
     * 启动时核对变更追踪触发器
     *
     * @param dataSource 数据源
     * @param catalog    注解目录
     * @return {@link ChangeTrackingTriggerChecker} 检查器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Bean
    public ChangeTrackingTriggerChecker changeTrackingTriggerChecker(DataSource dataSource, ChangeTrackingTableCatalog catalog) {
        return new ChangeTrackingTriggerChecker(catalog, dataSource);
    }
}
