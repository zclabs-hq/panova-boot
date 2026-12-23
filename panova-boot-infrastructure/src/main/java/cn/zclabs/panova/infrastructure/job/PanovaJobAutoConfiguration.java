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

package cn.zclabs.panova.infrastructure.job;

import cn.zclabs.panova.common.constants.Chars;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.Strings;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnMissingBean;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.web.server.context.WebServerInitializedEvent;
import org.springframework.context.ApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.core.task.AsyncTaskExecutor;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.net.*;
import java.time.Duration;
import java.util.Enumeration;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;

/**
 * 装配无 GPL 任务执行器，在当前应用就绪后扫描 {@link PanovaJob} 处理器、开启心跳注册与日志清理，停机时自动注销节点
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
@Slf4j
@AutoConfiguration
@EnableConfigurationProperties(JobExecutorProperties.class)
@ConditionalOnProperty(prefix = "panova.job.executor", name = "enabled", havingValue = "true")
public class PanovaJobAutoConfiguration {

    /**
     * 注册心跳与回调重发定时间隔（30 秒，与调度协议 BEAT_TIMEOUT 对齐）
     */
    private static final Duration HEARTBEAT_INTERVAL = Duration.ofSeconds(30);

    /**
     * 过期日志目录清理周期（每 12 小时执行一次）
     */
    private static final Duration LOG_CLEANUP_INTERVAL = Duration.ofHours(12);

    /**
     * 执行器工作池停机等待秒数
     */
    private static final int WORKER_AWAIT_SECONDS = 10;

    /**
     * 内置执行器协议入口路径
     */
    private static final String EXECUTOR_ENDPOINT_PATH = "/internal/job-executor";

    /**
     * 未获取到容器端口时的默认 Web 端口
     */
    private static final int DEFAULT_WEB_PORT = 8080;

    /**
     * 未探测到网卡地址时的本机回环地址
     */
    private static final String LOOPBACK_ADDRESS = "127.0.0.1";

    @Bean
    @ConditionalOnMissingBean
    public PanovaJobRegistry panovaJobRegistry() {
        return new PanovaJobRegistry();
    }

    @Bean
    @ConditionalOnMissingBean
    public PanovaJobFileLogger panovaJobFileLogger(JobExecutorProperties properties) {
        PanovaJobFileLogger logger = new PanovaJobFileLogger(properties.getLogPath(), properties.getLogRetentionDays());
        logger.initDirectories();
        return logger;
    }

    @Bean
    @ConditionalOnMissingBean(PanovaJobCallbackStore.class)
    public PanovaJobFileCallbackStore panovaJobFileCallbackStore(JobExecutorProperties properties) {
        PanovaJobFileCallbackStore store = new PanovaJobFileCallbackStore(properties.getLogPath());
        store.initDirectories();
        return store;
    }

    @Bean
    @ConditionalOnMissingBean
    public PanovaJobRegistryClient panovaJobRegistryClient(JobExecutorProperties properties) {
        return new PanovaJobRegistryClient(properties);
    }

    @Bean(name = "panovaJobWorkerExecutor", defaultCandidate = false)
    public SimpleAsyncTaskExecutor panovaJobWorkerExecutor(JobExecutorProperties properties) {
        SimpleAsyncTaskExecutor executor = new SimpleAsyncTaskExecutor("panova-job-worker-");
        executor.setVirtualThreads(true);
        executor.setConcurrencyLimit(properties.getMaxConcurrency());
        executor.setTaskTerminationTimeout(TimeUnit.SECONDS.toMillis(WORKER_AWAIT_SECONDS));
        return executor;
    }

    @Bean(name = "panovaJobDispatchExecutor", defaultCandidate = false)
    public ThreadPoolTaskExecutor panovaJobDispatchExecutor(JobExecutorProperties properties) {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(Math.max(64, properties.getMaxConcurrency() * 4));
        executor.setThreadNamePrefix("panova-job-dispatch-");
        executor.setWaitForTasksToCompleteOnShutdown(false);
        return executor;
    }

    @Bean(name = "panovaJobCallbackExecutor", defaultCandidate = false)
    public ThreadPoolTaskExecutor panovaJobCallbackExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(2);
        executor.setMaxPoolSize(4);
        executor.setAllowCoreThreadTimeOut(true);
        executor.setQueueCapacity(256);
        executor.setThreadNamePrefix("panova-job-cb-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(WORKER_AWAIT_SECONDS);
        return executor;
    }

    @Bean(name = "panovaJobScheduler", defaultCandidate = false)
    public ThreadPoolTaskScheduler panovaJobScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("panova-job-sched-");
        scheduler.setWaitForTasksToCompleteOnShutdown(true);
        scheduler.setAwaitTerminationSeconds(WORKER_AWAIT_SECONDS);
        return scheduler;
    }

    @Bean
    @ConditionalOnMissingBean
    public PanovaJobExecutorEngine panovaJobExecutorEngine(PanovaJobRegistry jobRegistry,
                                                           PanovaJobLogStore jobLogStore,
                                                           PanovaJobCallbackStore callbackStore,
                                                           PanovaJobRegistryClient registryClient,
                                                           @Qualifier("panovaJobWorkerExecutor") AsyncTaskExecutor workerExecutor,
                                                           @Qualifier("panovaJobDispatchExecutor") AsyncTaskExecutor dispatchExecutor,
                                                           @Qualifier("panovaJobCallbackExecutor") AsyncTaskExecutor callbackExecutor,
                                                           @Qualifier("panovaJobScheduler") ThreadPoolTaskScheduler jobScheduler) {
        return new PanovaJobExecutorEngine(jobRegistry, jobLogStore, callbackStore, registryClient,
            workerExecutor, dispatchExecutor, callbackExecutor, jobScheduler);
    }

    @Bean
    @ConditionalOnMissingBean
    public PanovaJobExecutorLifecycle panovaJobExecutorLifecycle(ApplicationContext applicationContext,
                                                                 JobExecutorProperties properties,
                                                                 PanovaJobRegistry jobRegistry,
                                                                 PanovaJobLogStore jobLogStore,
                                                                 PanovaJobRegistryClient registryClient,
                                                                 PanovaJobExecutorEngine executorEngine,
                                                                 @Qualifier("panovaJobScheduler") ThreadPoolTaskScheduler jobScheduler) {
        return new PanovaJobExecutorLifecycle(applicationContext, properties, jobRegistry, jobLogStore,
            registryClient, executorEngine, jobScheduler);
    }

    /**
     * 管理执行器生命周期：记录实际 Web 端口、就绪后启动扫描和心跳，停机时注销节点
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-04
     */
    @RequiredArgsConstructor
    public static class PanovaJobExecutorLifecycle {

        /**
         * 当前 Spring 容器，用于过滤子上下文事件
         */
        private final ApplicationContext applicationContext;

        /**
         * 执行器配置属性
         */
        private final JobExecutorProperties properties;

        /**
         * 处理器注册表
         */
        private final PanovaJobRegistry jobRegistry;

        /**
         * 日志存储器
         */
        private final PanovaJobLogStore jobLogStore;

        /**
         * 调度中心客户端
         */
        private final PanovaJobRegistryClient registryClient;

        /**
         * 任务执行引擎
         */
        private final PanovaJobExecutorEngine executorEngine;

        /**
         * 心跳与清理定时调度器
         */
        private final ThreadPoolTaskScheduler jobScheduler;

        /**
         * 监听到的 Web 服务实际端口
         */
        private volatile int actualWebPort;

        /**
         * 对调度中心生效的执行器注册基地址
         */
        private volatile String activeExecutorAddress;

        /**
         * 心跳注册定时任务句柄
         */
        private ScheduledFuture<?> heartbeatFuture;

        /**
         * 日志清理定时任务句柄
         */
        private ScheduledFuture<?> cleanupFuture;

        /**
         * 是否已完成启动
         */
        private boolean started;

        /**
         * 是否已完成停机
         */
        private boolean stopped;

        /**
         * 在内嵌 Web 服务器绑定端口后记录实际端口
         *
         * @param event Web 服务初始化事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        @EventListener(WebServerInitializedEvent.class)
        public void onWebServerInitialized(WebServerInitializedEvent event) {
            if (event.getApplicationContext() == applicationContext) {
                this.actualWebPort = event.getWebServer().getPort();
            }
        }

        /**
         * 在当前应用完全就绪后启动一次处理器扫描、心跳注册和日志清理任务
         *
         * @param event 应用就绪事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        @EventListener(ApplicationReadyEvent.class)
        public synchronized void startOnApplicationReady(ApplicationReadyEvent event) {
            if (event.getApplicationContext() != applicationContext || started || stopped) {
                return;
            }
            started = true;
            jobRegistry.scan(applicationContext, properties.getExcludedPackage());
            activeExecutorAddress = buildExecutorAddress();
            log.info("无 GPL 任务执行器已启动: appName={}, registerAddress={}",
                properties.getAppName(), activeExecutorAddress);

            // 1. 就绪后立即执行一次注册、遗留回调补发与过期日志清理，并调度后续周期任务
            registryClient.register(activeExecutorAddress);
            executorEngine.flushPendingCallbacks();
            heartbeatFuture = jobScheduler.scheduleWithFixedDelay(this::runHeartbeatTick, HEARTBEAT_INTERVAL);
            cleanupFuture = jobScheduler.scheduleWithFixedDelay(jobLogStore::cleanupExpiredLogs, LOG_CLEANUP_INTERVAL);
        }

        /**
         * 在当前应用关闭时取消心跳、停止执行引擎并从调度中心注销节点
         *
         * @param event 上下文关闭事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        @EventListener(ContextClosedEvent.class)
        public synchronized void stopOnContextClosed(ContextClosedEvent event) {
            if (event.getApplicationContext() == applicationContext) {
                stop();
            }
        }

        /**
         * 执行器停机清理，幂等执行
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public synchronized void stop() {
            // 1. 幂等标记停机状态，未启动时直接返回
            if (stopped) {
                return;
            }
            stopped = true;
            if (!started) {
                return;
            }

            // 2. 取消心跳与日志清理定时任务，停止执行引擎并向调度中心注销节点
            if (heartbeatFuture != null) {
                heartbeatFuture.cancel(false);
            }
            if (cleanupFuture != null) {
                cleanupFuture.cancel(false);
            }
            executorEngine.shutdown();
            if (StringUtils.isNotBlank(activeExecutorAddress)) {
                registryClient.unregister(activeExecutorAddress);
            }
            jobRegistry.clear();
        }

        /**
         * 返回当前生命周期使用的注册基地址
         *
         * @return {@link String} 注册基地址，尚未启动时为 null
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        public String currentExecutorAddress() {
            return activeExecutorAddress;
        }

        /**
         * 单次心跳周期：发送节点注册心跳并重试暂存失败的执行回调
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        private void runHeartbeatTick() {
            if (stopped) {
                return;
            }
            if (StringUtils.isNotBlank(activeExecutorAddress)) {
                registryClient.register(activeExecutorAddress);
            }
            executorEngine.flushPendingCallbacks();
        }

        /**
         * 构造向调度中心上报的执行器基地址：显式 address 优先，否则按 IP 与 Web 端口拼接内网端点
         *
         * @return {@link String} 不含末尾斜杠的完整 HTTP(S) 基地址
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        private String buildExecutorAddress() {
            if (StringUtils.isNotBlank(properties.getAddress())) {
                return Strings.CS.removeEnd(properties.getAddress().trim(), Chars.SLASH);
            }
            String host = StringUtils.isNotBlank(properties.getIp())
                ? properties.getIp().trim()
                : detectLocalIp();
            int port = properties.getPort() > 0
                ? properties.getPort()
                : (actualWebPort > 0 ? actualWebPort : DEFAULT_WEB_PORT);
            String contextPath = applicationContext.getEnvironment().getProperty("server.servlet.context-path", Chars.EMPTY);
            String normalizedPrefix = StringUtils.isBlank(contextPath) || Chars.SLASH.equals(contextPath.trim())
                ? Chars.EMPTY
                : Chars.SLASH + StringUtils.strip(contextPath.trim(), Chars.SLASH);
            return "http://%s:%d%s%s".formatted(host, port, normalizedPrefix, EXECUTOR_ENDPOINT_PATH);
        }

        /**
         * 探测本机可用的 IPv4 地址，优先非回环内网地址，不可用时回退 127.0.0.1
         *
         * @return {@link String} IPv4 地址文本
         * @author payne.zhuang
         * @since 1.0.0 - 2026-07-04
         */
        private static String detectLocalIp() {
            // 1. 优先读取主机默认非回环 IPv4 地址
            try {
                InetAddress localHost = InetAddress.getLocalHost();
                if (localHost instanceof Inet4Address && !localHost.isLoopbackAddress()) {
                    return localHost.getHostAddress();
                }
            } catch (UnknownHostException ignored) {
                // 回退到网卡扫描
            }

            // 2. 回退遍历启用中的物理网卡，未找到可用 IPv4 地址时使用本机回环地址
            try {
                Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
                while (interfaces != null && interfaces.hasMoreElements()) {
                    NetworkInterface networkInterface = interfaces.nextElement();
                    if (!networkInterface.isUp() || networkInterface.isLoopback() || networkInterface.isVirtual()) {
                        continue;
                    }
                    Enumeration<InetAddress> addresses = networkInterface.getInetAddresses();
                    while (addresses.hasMoreElements()) {
                        InetAddress candidate = addresses.nextElement();
                        if (candidate instanceof Inet4Address && !candidate.isLoopbackAddress()) {
                            return candidate.getHostAddress();
                        }
                    }
                }
            } catch (SocketException ignored) {
                // 扫描失败时使用本地回环地址
            }
            return LOOPBACK_ADDRESS;
        }
    }
}
