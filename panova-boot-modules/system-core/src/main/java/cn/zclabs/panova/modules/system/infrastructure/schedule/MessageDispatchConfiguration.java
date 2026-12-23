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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

import java.util.concurrent.ThreadPoolExecutor;

/**
 * 消息中心的线程池：一个处理线程负责领取，四个发送线程负责调用邮件和短信渠道，另有一个站内提醒心跳线程
 * 只能按名称注入，不作为默认的任务执行器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Configuration(proxyBeanMethods = false)
public class MessageDispatchConfiguration {

    /**
     * 停机时等待发送完成的秒数，与 SMTP 默认读写超时一致
     */
    private static final int SHUTDOWN_WAIT_SECONDS = 30;

    /**
     * 单线程领取消息和投递，同一时刻只有一轮在跑
     *
     * @return {@link ThreadPoolTaskExecutor} 处理线程
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Bean(defaultCandidate = false)
    public ThreadPoolTaskExecutor messageDispatchExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setQueueCapacity(1);
        executor.setThreadNamePrefix("message-dispatch-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(SHUTDOWN_WAIT_SECONDS);
        return executor;
    }

    /**
     * 发送线程；队列满时由处理线程自己发送，领取速度随之放慢
     *
     * @return {@link ThreadPoolTaskExecutor} 发送线程
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Bean(defaultCandidate = false)
    public ThreadPoolTaskExecutor messageSendExecutor() {
        ThreadPoolTaskExecutor executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(4);
        executor.setMaxPoolSize(4);
        executor.setQueueCapacity(100);
        executor.setRejectedExecutionHandler(new ThreadPoolExecutor.CallerRunsPolicy());
        executor.setThreadNamePrefix("message-send-");
        executor.setWaitForTasksToCompleteOnShutdown(true);
        executor.setAwaitTerminationSeconds(SHUTDOWN_WAIT_SECONDS);
        return executor;
    }

    /**
     * 站内提醒连接的心跳
     *
     * @return {@link ThreadPoolTaskScheduler} 心跳调度器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Bean(defaultCandidate = false)
    public ThreadPoolTaskScheduler messagePushScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(1);
        scheduler.setThreadNamePrefix("message-push-");
        return scheduler;
    }
}
