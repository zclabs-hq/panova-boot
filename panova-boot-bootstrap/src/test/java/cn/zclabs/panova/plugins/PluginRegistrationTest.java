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

package cn.zclabs.panova.plugins;

import com.baomidou.mybatisplus.core.handlers.MetaObjectHandler;
import com.baomidou.mybatisplus.extension.plugins.MybatisPlusInterceptor;
import cn.zclabs.panova.bootstrap.PluginAssemblyTestApplication;
import cn.zclabs.panova.infrastructure.datascope.compile.DataScopeCompiler;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.ResourceFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterCompiler;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterStatementRegistry;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import cn.zclabs.panova.modules.system.application.service.SysMonitorService;
import cn.zclabs.panova.modules.system.infrastructure.monitor.MonitorTrendSampler;
import cn.zclabs.panova.modules.system.infrastructure.persistence.mapper.SysUserMapper;
import cn.zclabs.panova.modules.system.infrastructure.schedule.MonitorAlertCheckJob;
import cn.zclabs.panova.plugins.ip.region.api.IpRegionProvider;
import cn.zclabs.panova.plugins.ip.region.ip2region.Ip2regionProvider;
import cn.zclabs.panova.plugins.job.scheduler.bridge.JobBridgeAutoConfiguration;
import cn.zclabs.panova.plugins.log.storage.api.LogStorage;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import cn.zclabs.panova.plugins.log.storage.postgres.PostgresLogStorageProperties;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionManager;
import cn.zclabs.panova.plugins.log.storage.postgres.partition.LogPartitionPlanner;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.PostgresLogTableNames;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.assembler.*;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogExceptionMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogOperationMapper;
import cn.zclabs.panova.plugins.log.storage.postgres.schedule.LogPartitionCleanupJob;
import cn.zclabs.panova.plugins.log.storage.postgres.schedule.LogPartitionCreationJob;
import cn.zclabs.panova.plugins.log.storage.postgres.startup.ChangeTrackingTriggerChecker;
import cn.zclabs.panova.plugins.log.storage.postgres.startup.LogPartitionInitializer;
import org.apache.commons.lang3.BooleanUtils;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Lazy;
import org.springframework.context.annotation.Primary;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 四种插件登记组合共用生产扫描范围和 MyBatis 配置，核对关闭时不装配、开启时加载 SQL 语句且只装配一套拦截器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class PluginRegistrationTest {

    /**
     * 用来验证插件装配后异常日志分组可查询的测试分组
     */
    private static final String PLUGIN_EXCEPTION_GROUP =
        "cn.zclabs.panova.plugins.log.storage.postgres.persistence.mapper.LogExceptionMapper.selectGroupPage";

    @Test
    void bothOffKeepsBusinessMapperAndSkipsPluginAssembly() throws ClassNotFoundException {
        assertClasspathHoldsImplementations();
        try (ConfigurableApplicationContext context = startAssembly(false, false)) {
            assertBusinessMybatisReady(context);
            assertPluginRuntimeAbsent(context);
            assertThat(context.getBeanNamesForType(IpRegionProvider.class)).isEmpty();
            assertPluginStatementsAbsent(context);
            assertSharedMybatisOnce(context);
        }
    }

    @Test
    void missingSwitchesLeavePluginsDisabled() {
        try (ConfigurableApplicationContext context = startAssembly(null, null)) {
            assertThat(context.getEnvironment().containsProperty("panova.plugins.log-storage-postgres.enabled"))
                .isFalse();
            assertThat(context.getEnvironment().containsProperty("panova.plugins.ip-region-ip2region.enabled"))
                .isFalse();
            assertBusinessMybatisReady(context);
            assertPluginRuntimeAbsent(context);
            assertThat(context.getBeanNamesForType(IpRegionProvider.class)).isEmpty();
            assertPluginStatementsAbsent(context);
            assertSharedMybatisOnce(context);
        }
    }

    @Test
    void postgresOnlyLoadsPluginXmlAndCheckersWithoutIp() {
        try (ConfigurableApplicationContext context = startAssembly(true, false)) {
            assertBusinessMybatisReady(context);
            assertPostgresCompleteEntry(context);
            assertThat(context.getBeanNamesForType(IpRegionProvider.class)).isEmpty();
            assertSharedMybatisOnce(context);
        }
    }

    @Test
    void ipOnlyRegistersProviderWithoutLogPlugin() {
        try (ConfigurableApplicationContext context = startAssembly(false, true)) {
            assertBusinessMybatisReady(context);
            assertPluginRuntimeAbsent(context);
            assertPluginStatementsAbsent(context);
            assertThat(context.getBeanNamesForType(IpRegionProvider.class)).hasSize(1);
            assertSharedMybatisOnce(context);
        }
    }

    @Test
    void postgresAndIpRegisterCompleteEntryAndSingleMybatisChain() {
        try (ConfigurableApplicationContext context = startAssembly(true, true)) {
            assertBusinessMybatisReady(context);
            assertPostgresCompleteEntry(context);
            assertThat(context.getBeanNamesForType(IpRegionProvider.class)).hasSize(1);
            assertSharedMybatisOnce(context);
        }
    }

    /**
     * 实现 JAR 在测试 classpath，与插件开关无关
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private void assertClasspathHoldsImplementations() throws ClassNotFoundException {
        assertNotNull(Class.forName(Ip2regionProvider.class.getName()));
        assertNotNull(Class.forName(
            "cn.zclabs.panova.plugins.log.storage.postgres.persistence.PostgresLogStorage"));
    }

    /**
     * 业务 Mapper 已登记，且 SqlSessionFactory 已加载业务语句
     *
     * @param context 应用上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private void assertBusinessMybatisReady(ConfigurableApplicationContext context) {
        assertThat(context.getBeanNamesForType(SysUserMapper.class)).hasSize(1);
        assertThat(context.getBean(SysUserMapper.class)).isNotNull();
        assertThat(mappedStatementNames(context))
            .anyMatch(name -> name.contains("SysUserMapper"));
    }

    /**
     * 未登记时插件 Bean、任务、检查器和 XML 语句都不存在
     *
     * @param context 应用上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private void assertPluginRuntimeAbsent(ConfigurableApplicationContext context) {
        assertThat(context.getBeanNamesForType(LogStorage.class)).isEmpty();
        assertThat(context.getBeanNamesForType(PostgresLogOperationAssembler.class)).isEmpty();
        assertThat(context.getBeanNamesForType(PostgresLogApiAssembler.class)).isEmpty();
        assertThat(context.getBeanNamesForType(PostgresLogExceptionAssembler.class)).isEmpty();
        assertThat(context.getBeanNamesForType(PostgresLogLoginAssembler.class)).isEmpty();
        assertThat(context.getBeanNamesForType(PostgresLogDataChangeAssembler.class)).isEmpty();
        assertThat(context.getBeanNamesForType(LogOperationMapper.class)).isEmpty();
        assertThat(context.getBeanNamesForType(LogExceptionMapper.class)).isEmpty();
        assertThat(context.getBeanNamesForType(LogPartitionCreationJob.class)).isEmpty();
        assertThat(context.getBeanNamesForType(LogPartitionCleanupJob.class)).isEmpty();
        assertThat(context.getBeanNamesForType(LogPartitionInitializer.class)).isEmpty();
        assertThat(context.getBeanNamesForType(ChangeTrackingTriggerChecker.class)).isEmpty();
        assertThat(context.getBeanNamesForType(JobBridgeAutoConfiguration.class)).isEmpty();
    }

    /**
     * 确认 PostgreSQL 插件已加载 Mapper XML、日志存储和分区任务，启动检查组件使用实际实现
     *
     * @param context 应用上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private void assertPostgresCompleteEntry(ConfigurableApplicationContext context) {
        assertThat(context.getBeanNamesForType(LogStorage.class)).containsExactly("postgresLogStorage");
        assertThat(context.getBeanNamesForType(LogOperationMapper.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(LogExceptionMapper.class)).hasSize(1);
        assertThat(context.getBeanNamesForType(LogPartitionCreationJob.class))
            .containsExactly("logPartitionCreationJob");
        assertThat(context.getBeanNamesForType(LogPartitionCleanupJob.class))
            .containsExactly("logPartitionCleanupJob");
        assertThat(context.getBeanNamesForType(LogPartitionInitializer.class))
            .containsExactly("logPartitionInitializer");
        assertThat(context.getBeanNamesForType(ChangeTrackingTriggerChecker.class))
            .containsExactly("changeTrackingTriggerChecker");
        LogPartitionInitializer partitionInitializer = context.getBean(LogPartitionInitializer.class);
        ChangeTrackingTriggerChecker triggerChecker = context.getBean(ChangeTrackingTriggerChecker.class);
        assertThat(partitionInitializer.getClass()).isEqualTo(LogPartitionInitializer.class);
        assertThat(triggerChecker.getClass()).isEqualTo(ChangeTrackingTriggerChecker.class);
        assertThat(mappedStatementNames(context)).contains(PLUGIN_EXCEPTION_GROUP);
    }

    /**
     * 未登记时 plugin-mapper XML 不得进入 mappedStatements
     *
     * @param context 应用上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private void assertPluginStatementsAbsent(ConfigurableApplicationContext context) {
        assertThat(mappedStatementNames(context))
            .noneMatch(name -> name.contains("plugins.log.storage.postgres"));
    }

    /**
     * 基础拦截器与自动填充只有一套
     *
     * @param context 应用上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private void assertSharedMybatisOnce(ConfigurableApplicationContext context) {
        assertThat(context.getBeansOfType(MybatisPlusInterceptor.class)).hasSize(1);
        assertThat(context.getBeansOfType(MetaObjectHandler.class)).hasSize(1);
        long interceptorCount = context.getBean(SqlSessionFactory.class).getConfiguration()
            .getInterceptors().stream()
            .filter(MybatisPlusInterceptor.class::isInstance)
            .count();
        assertThat(interceptorCount).isEqualTo(1);
    }

    /**
     * 读取实际 SqlSessionFactory 已装载的语句名
     *
     * @param context 应用上下文
     * @return {@link Set} 语句名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private Set<String> mappedStatementNames(ConfigurableApplicationContext context) {
        return new LinkedHashSet<>(context.getBean(SqlSessionFactory.class)
            .getConfiguration().getMappedStatementNames());
    }

    /**
     * 共用组件扫描范围和 MyBatis 配置，按指定的插件开关启动测试上下文
     *
     * @param postgres 是否启用 PostgreSQL，null 表示不配置开关
     * @param ip       是否启用 ip2region，null 表示不配置开关
     * @return {@link ConfigurableApplicationContext} 已启动上下文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private ConfigurableApplicationContext startAssembly(Boolean postgres, Boolean ip) {
        // 1. 使用独立 H2 库和公共 MyBatis 配置，关闭 Redis 与迁移自动配置
        SpringApplicationBuilder builder = new SpringApplicationBuilder(PluginAssemblyTestApplication.class)
            .sources(PluginAssemblySupportConfiguration.class)
            .web(WebApplicationType.NONE)
            .lazyInitialization(true)
            .properties(
                "spring.profiles.active=plugin-assembly",
                "spring.profiles.default=plugin-assembly",
                "spring.datasource.url=jdbc:h2:mem:plugin-assembly-"
                    + comboName(BooleanUtils.isTrue(postgres), BooleanUtils.isTrue(ip))
                    + ";MODE=PostgreSQL;DB_CLOSE_DELAY=-1;DATABASE_TO_LOWER=TRUE",
                "spring.datasource.username=sa",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "mybatis-plus.mapper-locations=classpath*:mapper/**/*.xml",
                "mybatis-plus.global-config.banner=false",
                "panova.trace.accept-inbound=false",
                "panova.job.executor.admin-addresses=http://localhost:8090/job-admin",
                "panova.job.executor.access-token=test-token",
                "spring.main.allow-bean-definition-overriding=true",
                "spring.autoconfigure.exclude="
                    + "org.springframework.boot.data.redis.autoconfigure.DataRedisAutoConfiguration,"
                    + "org.springframework.boot.data.redis.autoconfigure.DataRedisRepositoriesAutoConfiguration,"
                    + "org.springframework.boot.flyway.autoconfigure.FlywayAutoConfiguration");

        // 2. 启用日志插件时替换分区读写，再传入本次要验证的插件开关
        if (BooleanUtils.isTrue(postgres)) {
            builder.sources(PostgresPartitionIoStubConfiguration.class);
        }
        List<String> arguments = new ArrayList<>(List.of(
            "--spring.profiles.active=plugin-assembly",
            "--spring.main.lazy-initialization=true",
            "--spring.main.web-application-type=none"));
        if (postgres != null) {
            arguments.add("--panova.plugins.log-storage-postgres.enabled=" + postgres);
        }
        if (ip != null) {
            arguments.add("--panova.plugins.ip-region-ip2region.enabled=" + ip);
        }

        // 未配置插件开关时使用测试专用配置，避免读取应用配置中的默认开关
        if (postgres == null && ip == null) {
            arguments.add("--spring.config.name=plugin-assembly");
        } else {
            arguments.add("--panova.plugins.job-bridge.enabled=false");
        }

        return builder.run(arguments.toArray(String[]::new));
    }

    /**
     * 组合名，隔离内存库
     *
     * @param postgres 是否登记 PostgreSQL
     * @param ip       是否登记 ip2region
     * @return {@link String} 组合名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private String comboName(boolean postgres, boolean ip) {
        return (postgres ? "pg" : "nopg") + "-" + (ip ? "ip" : "noip");
    }

    /**
     * 替换表格配对与版本检查的外部调用，保留生产 MyBatis 拦截器装配所需依赖
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class PluginAssemblySupportConfiguration {

        /**
         * 不提供 MVC 映射，使装配测试不注册业务表格
         *
         * @return {@link FilterableTableRegistry} 空注册表
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public FilterableTableRegistry filterableTableRegistry() {
            return new FilterableTableRegistry(emptyProvider());
        }

        /**
         * 不提供 SQL 会话工厂，使装配测试不校验业务 Mapper 的字段
         *
         * @param tables 表格目录
         * @return {@link FilterStatementRegistry} SQL 注册表
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public FilterStatementRegistry filterStatementRegistry(FilterableTableRegistry tables) {
            return new FilterStatementRegistry(emptyProvider(), tables);
        }

        /**
         * 资源目录，装配测试不加载业务资源
         *
         * @return {@link DataResourceRegistry} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public DataResourceRegistry dataResourceRegistry() {
            return mock(DataResourceRegistry.class);
        }

        /**
         * 字段占位符
         *
         * @return {@link FilterFieldPlaceholder} 标记
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public FilterFieldPlaceholder filterFieldPlaceholder() {
            return new FilterFieldPlaceholder();
        }

        /**
         * 数据范围编译器，装配测试不编译真实条件
         *
         * @return {@link DataScopeCompiler} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        @Lazy
        public DataScopeCompiler dataScopeCompiler() {
            return mock(DataScopeCompiler.class);
        }

        /**
         * 表格筛选编译器，装配测试不编译真实条件
         *
         * @return {@link TableFilterCompiler} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public TableFilterCompiler tableFilterCompiler() {
            return mock(TableFilterCompiler.class);
        }

        /**
         * 授权筛选编译器，装配测试不编译真实条件
         *
         * @return {@link ResourceFilterCompiler} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public ResourceFilterCompiler resourceFilterCompiler() {
            return mock(ResourceFilterCompiler.class);
        }

        /**
         * 系统监控用例，装配测试排除了 Redis，应用就绪时不做真实订阅
         *
         * @return {@link SysMonitorService} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        public SysMonitorService sysMonitorService() {
            return mock(SysMonitorService.class);
        }

        /**
         * 监控趋势后台采样器，装配测试排除了 Redis，应用就绪时不启动采样调度
         *
         * @return {@link MonitorTrendSampler} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        @Bean
        public MonitorTrendSampler monitorTrendSampler() {
            return mock(MonitorTrendSampler.class);
        }

        /**
         * 监控告警巡检任务，装配测试排除了 Redis，应用就绪时不启动进程内巡检
         *
         * @return {@link MonitorAlertCheckJob} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-06
         */
        @Bean
        public MonitorAlertCheckJob monitorAlertCheckJob() {
            return mock(MonitorAlertCheckJob.class);
        }

        /**
         * 空 ObjectProvider
         *
         * @param <T> 元素类型
         * @return {@link ObjectProvider} 空提供器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        private static <T> ObjectProvider<T> emptyProvider() {
            return new ObjectProvider<>() {
                @Override
                public T getObject() {
                    throw new NoSuchElementException();
                }

                @Override
                public T getObject(Object... args) {
                    throw new NoSuchElementException();
                }

                @Override
                public T getIfAvailable() {
                    return null;
                }

                @Override
                public T getIfUnique() {
                    return null;
                }

                @Override
                public Stream<T> stream() {
                    return Stream.empty();
                }

                @Override
                public Stream<T> orderedStream() {
                    return Stream.empty();
                }
            };
        }
    }

    /**
     * 覆盖分区管理器的库读写，让真实 {@link LogPartitionInitializer} 能完成 afterPropertiesSet
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @TestConfiguration(proxyBeanMethods = false)
    static class PostgresPartitionIoStubConfiguration {

        /**
         * 按当前计划返回分区名，不连 PostgreSQL
         *
         * @param properties 插件配置
         * @return {@link LogPartitionManager} 替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        @Bean
        @Primary
        public LogPartitionManager stubLogPartitionManager(PostgresLogStorageProperties properties) {
            LogPartitionManager manager = mock(LogPartitionManager.class);
            when(manager.listPartitionNames(anyString())).thenAnswer(invocation ->
                plannedNames(invocation.getArgument(0), properties));
            when(manager.countDefaultRows(anyString())).thenReturn(0L);
            return manager;
        }

        /**
         * 按与检查器相同的规则算出分区名
         *
         * @param parentTable 父表
         * @param properties 插件配置
         * @return {@link Set} 分区名
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-03
         */
        private static Set<String> plannedNames(String parentTable, PostgresLogStorageProperties properties) {
            LogType type = Arrays.stream(LogType.values())
                .filter(candidate -> PostgresLogTableNames.tableName(candidate).equals(parentTable))
                .findFirst()
                .orElseThrow();
            return LogPartitionPlanner.planPartitions(
                    parentTable,
                    properties.getTables().settingsOf(type).getPartition(),
                    Instant.now(),
                    properties.getPartition().getCreateAheadDays(),
                    properties.getPartition().getCreateAheadMonths())
                .stream()
                .map(LogPartitionPlanner.PartitionDefinition::partitionName)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        }
    }
}
