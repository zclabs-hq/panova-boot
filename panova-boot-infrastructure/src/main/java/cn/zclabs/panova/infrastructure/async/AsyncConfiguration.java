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

package cn.zclabs.panova.infrastructure.async;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskDecorator;
import org.springframework.scheduling.annotation.EnableAsync;

/**
 * 异步任务配置，启用 {@code @Async} 并注册跨线程 {@link ContextTaskDecorator}
 * <p>
 * 线程池参数由 Spring Boot 根据 {@code spring.task.execution.*} 自动配置，使用 {@code @Async} 或
 * {@code @Async("applicationTaskExecutor")} 调度任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
@EnableAsync
@Configuration(proxyBeanMethods = false)
public class AsyncConfiguration {

    /**
     * Spring Boot 会把唯一的 TaskDecorator Bean 装到 applicationTaskExecutor
     *
     * @return {@link TaskDecorator} 跨线程上下文装饰器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    @Bean
    public TaskDecorator contextTaskDecorator() {
        return new ContextTaskDecorator();
    }
}
