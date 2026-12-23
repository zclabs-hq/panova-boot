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

package cn.zclabs.panova.plugins.job.scheduler.bridge;

import cn.zclabs.panova.infrastructure.datascope.DataScopeRuntimeProvider;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimitProvider;
import cn.zclabs.panova.modules.system.api.message.SysMessageApi;
import cn.zclabs.panova.plugins.job.scheduler.bridge.client.JobBridgeClient;
import cn.zclabs.panova.plugins.job.scheduler.bridge.config.JobBridgeProperties;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobAlarmBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobCodeBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobExecutionBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobExecutorBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobBridgeHandlerMappingRegistrar;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobOverviewBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.controller.JobTaskBridgeController;
import cn.zclabs.panova.plugins.job.scheduler.bridge.scope.JobBridgeScopeSerializer;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobBridgeMigrationDescriptor;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobBridgeMonitorHealthProvider;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobDataResourceProvider;
import cn.zclabs.panova.plugins.job.scheduler.bridge.spi.JobMessageSceneProvider;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.web.servlet.mvc.method.annotation.RequestMappingHandlerMapping;

import java.util.List;

/**
 * 任务调度无 GPL 薄代理插件自动装配入口，受 {@code panova.plugins.job-bridge.enabled} 控制开关
 * <p>
 * 插件实现类不加组件注解，全部 Bean 在本自动配置类中显式声明，
 * 并在 Web 环境下由 {@link JobBridgeHandlerMappingRegistrar} 注册 {@code /job/management/**}
 * 与 {@code /internal/job-bridge/alarm} 端点映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@AutoConfiguration
@ConditionalOnProperty(prefix = "panova.plugins.job-bridge", name = "enabled", havingValue = "true")
@EnableConfigurationProperties(JobBridgeProperties.class)
public class JobBridgeAutoConfiguration {

    /**
     * 注册任务调度平台数据资源定义，使角色数据权限页面可配置三条调度资源规则
     *
     * @return {@link JobDataResourceProvider} 数据资源提供方
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Bean
    public JobDataResourceProvider jobDataResourceProvider() {
        return new JobDataResourceProvider();
    }

    /**
     * 注册任务失败告警消息场景定义
     *
     * @return {@link JobMessageSceneProvider} 消息场景提供方
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    @Bean
    public JobMessageSceneProvider jobMessageSceneProvider() {
        return new JobMessageSceneProvider();
    }

    /**
     * 注册插件 Flyway 迁移描述，初始化预置模板与调度字典
     *
     * @return {@link JobBridgeMigrationDescriptor} 模块迁移描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Bean
    public JobBridgeMigrationDescriptor jobBridgeMigrationDescriptor() {
        return new JobBridgeMigrationDescriptor();
    }

    /**
     * 注册调度数据范围快照生成器
     *
     * @param runtimeProviderProvider 角色数据范围运行时提供方
     * @param limitProviderProvider   高级筛选上限提供方
     * @return {@link JobBridgeScopeSerializer} 数据范围序列化器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Bean
    public JobBridgeScopeSerializer jobBridgeScopeSerializer(
        ObjectProvider<DataScopeRuntimeProvider> runtimeProviderProvider,
        ObjectProvider<TableFilterLimitProvider> limitProviderProvider) {
        return new JobBridgeScopeSerializer(runtimeProviderProvider, limitProviderProvider);
    }

    /**
     * 注册对接独立调度服务 {@code panova-job-server} 的内网 HTTP 客户端
     *
     * @param properties      桥接插件配置属性
     * @param scopeSerializer 数据范围序列化器
     * @return {@link JobBridgeClient} 内网代理客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Bean
    public JobBridgeClient jobBridgeClient(JobBridgeProperties properties, JobBridgeScopeSerializer scopeSerializer) {
        return new JobBridgeClient(properties, scopeSerializer);
    }

    /**
     * 注册独立调度服务监控健康探针 SPI，向系统监控上报调度中心连通状态
     *
     * @param properties 桥接插件配置属性
     * @return {@link JobBridgeMonitorHealthProvider} 调度中心健康探针
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Bean
    public JobBridgeMonitorHealthProvider jobBridgeMonitorHealthProvider(JobBridgeProperties properties) {
        return new JobBridgeMonitorHealthProvider(properties);
    }

    /**
     * 注册调度概览桥接控制器
     *
     * @param jobBridgeClient 内网代理客户端
     * @return {@link JobOverviewBridgeController} 概览桥接控制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Bean
    public JobOverviewBridgeController jobOverviewBridgeController(JobBridgeClient jobBridgeClient) {
        return new JobOverviewBridgeController(jobBridgeClient);
    }

    /**
     * 注册执行器分组桥接控制器
     *
     * @param jobBridgeClient 内网代理客户端
     * @param operationLog    操作审计记录器
     * @return {@link JobExecutorBridgeController} 执行器桥接控制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Bean
    public JobExecutorBridgeController jobExecutorBridgeController(JobBridgeClient jobBridgeClient,
                                                                   OperationLogRecorder operationLog) {
        return new JobExecutorBridgeController(jobBridgeClient, operationLog);
    }

    /**
     * 注册调度任务桥接控制器
     *
     * @param jobBridgeClient 内网代理客户端
     * @param operationLog    操作审计记录器
     * @return {@link JobTaskBridgeController} 任务桥接控制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Bean
    public JobTaskBridgeController jobTaskBridgeController(JobBridgeClient jobBridgeClient,
                                                           OperationLogRecorder operationLog) {
        return new JobTaskBridgeController(jobBridgeClient, operationLog);
    }

    /**
     * 注册执行记录与日志桥接控制器
     *
     * @param jobBridgeClient 内网代理客户端
     * @param operationLog    操作审计记录器
     * @return {@link JobExecutionBridgeController} 执行记录桥接控制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Bean
    public JobExecutionBridgeController jobExecutionBridgeController(JobBridgeClient jobBridgeClient,
                                                                     OperationLogRecorder operationLog) {
        return new JobExecutionBridgeController(jobBridgeClient, operationLog);
    }

    /**
     * 注册任务代码与历史桥接控制器
     *
     * @param jobBridgeClient 内网代理客户端
     * @param operationLog    操作审计记录器
     * @return {@link JobCodeBridgeController} 任务代码桥接控制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-18
     */
    @Bean
    public JobCodeBridgeController jobCodeBridgeController(JobBridgeClient jobBridgeClient,
                                                           OperationLogRecorder operationLog) {
        return new JobCodeBridgeController(jobBridgeClient, operationLog);
    }

    /**
     * 注册任务失败告警回调控制器
     *
     * @param properties            桥接插件配置属性
     * @param sysMessageApiProvider 平台消息中心 API 提供方
     * @return {@link JobAlarmBridgeController} 告警回调控制器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    @Bean
    public JobAlarmBridgeController jobAlarmBridgeController(JobBridgeProperties properties,
                                                             ObjectProvider<SysMessageApi> sysMessageApiProvider) {
        return new JobAlarmBridgeController(properties, sysMessageApiProvider);
    }

    /**
     * 在 Servlet Web 环境下注册全部 {@code job-bridge} 路由映射
     *
     * @param handlerMapping        Spring MVC 请求映射处理器
     * @param overviewController    概览桥接控制器
     * @param executorController    执行器桥接控制器
     * @param taskController        任务桥接控制器
     * @param executionController   执行记录桥接控制器
     * @param codeController        任务代码桥接控制器
     * @param alarmController       告警回调控制器
     * @return {@link JobBridgeHandlerMappingRegistrar} 路由映射注册器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @Bean
    @ConditionalOnWebApplication(type = ConditionalOnWebApplication.Type.SERVLET)
    public JobBridgeHandlerMappingRegistrar jobBridgeHandlerMappingRegistrar(
        @Qualifier("requestMappingHandlerMapping") RequestMappingHandlerMapping handlerMapping,
        JobOverviewBridgeController overviewController,
        JobExecutorBridgeController executorController,
        JobTaskBridgeController taskController,
        JobExecutionBridgeController executionController,
        JobCodeBridgeController codeController,
        JobAlarmBridgeController alarmController) {
        return new JobBridgeHandlerMappingRegistrar(handlerMapping, List.of(
            overviewController,
            executorController,
            taskController,
            executionController,
            codeController,
            alarmController));
    }
}
