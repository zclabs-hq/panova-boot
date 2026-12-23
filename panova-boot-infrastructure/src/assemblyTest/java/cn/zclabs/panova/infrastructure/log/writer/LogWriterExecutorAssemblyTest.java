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

import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.async.AsyncConfiguration;
import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.task.TaskExecutionAutoConfiguration;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.task.TaskExecutor;
import org.springframework.scheduling.annotation.Async;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 日志写入执行器不能挤掉 Boot 自动配置的业务执行器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogWriterExecutorAssemblyTest {

    /**
     * 带业务执行器自动配置和日志写入器的容器
     */
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
        .withConfiguration(AutoConfigurations.of(TaskExecutionAutoConfiguration.class))
        .withUserConfiguration(AsyncConfiguration.class, LogWriterConfiguration.class, ProbeConfiguration.class);

    @Test
    void bootCreatesBothExecutorsAndAsyncUsesBusinessPool() {
        runner.run(context -> {
            assertNotNull(context.getBean("applicationTaskExecutor"));
            assertNotNull(context.getBean("logWriterExecutor"));
            ThreadPoolTaskExecutor logWriter = context.getBean("logWriterExecutor", ThreadPoolTaskExecutor.class);
            TaskExecutor application = context.getBean("applicationTaskExecutor", TaskExecutor.class);

            CountDownLatch occupied = new CountDownLatch(1);
            CountDownLatch release = new CountDownLatch(1);
            logWriter.execute(() -> {
                occupied.countDown();
                try {
                    release.await(5, TimeUnit.SECONDS);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                }
            });
            assertTrue(occupied.await(2, TimeUnit.SECONDS));

            AsyncProbe probe = context.getBean(AsyncProbe.class);
            UserContextHolder.set(admin());
            try {
                CompletableFuture<String> future = probe.echoAccount();
                assertEquals("admin", future.get(3, TimeUnit.SECONDS));
            } finally {
                UserContextHolder.clear();
                release.countDown();
            }
            assertTrue(application instanceof ThreadPoolTaskExecutor);
        });
    }

    private static UserContext admin() {
        return new UserContext(99L, "admin", "admin", null, null, List.of(), List.of("PLATFORM_ADMIN"),
            List.of(), null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }

    /**
     * 提供默认 @Async 探测 Bean
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @Configuration(proxyBeanMethods = false)
    static class ProbeConfiguration {

        @Bean
        AsyncProbe asyncProbe() {
            return new AsyncProbe();
        }
    }

    /**
     * 默认 {@code @Async} 使用 {@code applicationTaskExecutor}，任务应读到提交时的用户上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    static class AsyncProbe {

        /**
         * 返回异步工作线程中的账号，用于验证上下文随任务传播
         *
         * @return {@link CompletableFuture} 工作线程读到的账号
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-02
         */
        @Async
        public CompletableFuture<String> echoAccount() {
            ThreadContext restored = ThreadContext.capture();
            assertNotNull(restored);
            return CompletableFuture.completedFuture(UserContextHolder.get().account());
        }
    }
}
