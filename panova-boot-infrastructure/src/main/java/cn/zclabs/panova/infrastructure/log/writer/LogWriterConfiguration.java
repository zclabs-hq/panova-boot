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

package cn.zclabs.panova.infrastructure.log.writer;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

/**
 * 日志写入专用的单线程执行器，不走 applicationTaskExecutor 是为了不占业务线程池、且写入线程不需要上下文传播
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
@Configuration(proxyBeanMethods = false)
public class LogWriterConfiguration {

    /**
     * 日志执行器停机时等待剩余任务完成的秒数
     *
     * @since 1.0.0 - 2026-05-02
     */
    private static final int SHUTDOWN_WAIT_SECONDS = 10;


    /**
     * 日志写入单线程执行器
     *
     * @return {@link ThreadPoolTaskExecutor} 写入执行器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Bean(defaultCandidate = false)
    public ThreadPoolTaskExecutor logWriterExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(0);
        executor.setThreadNamePrefix("log-writer-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(SHUTDOWN_WAIT_SECONDS);
        return executor;
    }
}
