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

package cn.zclabs.panova.modules.system.infrastructure.monitor;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.concurrent.ThreadPoolTaskScheduler;

/**
 * 系统监控后台调度器配置，仅按名称注入，不覆盖全局默认调度器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(MonitorProperties.class)
public class MonitorConfiguration {

    /**
     * 监控定时采样与本地告警巡检共用的 Spring 托管调度器
     *
     * @return {@link ThreadPoolTaskScheduler} 监控任务调度器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Bean(defaultCandidate = false)
    public ThreadPoolTaskScheduler monitorTaskScheduler() {
        ThreadPoolTaskScheduler scheduler = new ThreadPoolTaskScheduler();
        scheduler.setPoolSize(2);
        scheduler.setThreadNamePrefix("monitor-sampler-");
        return scheduler;
    }
}
