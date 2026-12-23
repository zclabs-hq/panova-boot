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

import cn.zclabs.panova.infrastructure.job.protocol.JobCallbackItemPayload;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.support.GenericApplicationContext;
import org.springframework.core.task.SimpleAsyncTaskExecutor;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 验证 {@link PanovaJobAutoConfiguration} 与 {@link JobExecutorProperties} 的开关条件、参数校验及生命周期事件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-05
 */
class PanovaJobAutoConfigurationTest {

    /**
     * 临时日志目录
     */
    @TempDir
    private Path logDirectory;

    @Test
    void disabledByDefaultAndSkipsRequiredRemoteValidation() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PanovaJobAutoConfiguration.class))
            .withUserConfiguration(BindingOnlyConfiguration.class)
            .run(context -> {
                assertThat(context).hasNotFailed();
                JobExecutorProperties properties = context.getBean(JobExecutorProperties.class);
                assertThat(properties.isEnabled()).isFalse();
                assertThat(properties.getLogPath()).isEqualTo("./panova-data/logs/job");
                assertThat(properties.getMaxConcurrency()).isEqualTo(64);
                assertThat(context).doesNotHaveBean(PanovaJobExecutorEngine.class);
                assertThat(context).doesNotHaveBean(PanovaJobRegistryClient.class);
            });
    }

    @Test
    void validatesRequiredPropertiesOnlyWhenEnabled() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(BindingOnlyConfiguration.class);

        runner.withPropertyValues("panova.job.executor.enabled=true")
            .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues(
                "panova.job.executor.enabled=true",
                "panova.job.executor.admin-addresses=localhost:8090/job-admin",
                "panova.job.executor.access-token=secret")
            .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues(
                "panova.job.executor.enabled=true",
                "panova.job.executor.admin-addresses=http://127.0.0.1:8090/job-admin",
                "panova.job.executor.access-token=secret",
                "panova.job.executor.max-concurrency=0")
            .run(context -> assertThat(context).hasFailed());
        runner.withPropertyValues(
                "panova.job.executor.enabled=true",
                "panova.job.executor.admin-addresses=http://127.0.0.1:8090/job-admin",
                "panova.job.executor.access-token=secret")
            .run(context -> assertThat(context).hasNotFailed());
    }

    @Test
    void usesVirtualThreadsWithConfiguredConcurrencyLimit() {
        new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(PanovaJobAutoConfiguration.class))
            .withPropertyValues(
                "panova.job.executor.enabled=true",
                "panova.job.executor.admin-addresses=http://127.0.0.1:8090/job-admin",
                "panova.job.executor.access-token=executor-token",
                "panova.job.executor.max-concurrency=32",
                "panova.job.executor.log-path=%s".formatted(logDirectory))
            .run(context -> {
                assertThat(context).hasNotFailed();
                SimpleAsyncTaskExecutor worker =
                    context.getBean("panovaJobWorkerExecutor", SimpleAsyncTaskExecutor.class);
                assertThat(worker.getConcurrencyLimit()).isEqualTo(32);
                assertThat(context.getBean("panovaJobDispatchExecutor", ThreadPoolTaskExecutor.class)).isNotNull();
                assertThat(context.getBean("panovaJobCallbackExecutor", ThreadPoolTaskExecutor.class)).isNotNull();
                assertThat(context.getBean(PanovaJobCallbackStore.class)).isNotNull();

                var threadSnapshot = worker.submit(() -> new WorkerThreadSnapshot(
                    Thread.currentThread().isVirtual(),
                    Thread.currentThread().getName())).get(5, TimeUnit.SECONDS);
                assertThat(threadSnapshot.virtual()).isTrue();
                assertThat(threadSnapshot.name()).startsWith("panova-job-worker-");
            });
    }

    /**
     * 记录执行任务时的线程属性
     *
     * @param virtual 是否虚拟线程
     * @param name    线程名称
     * @since 1.0.0 - 2026-07-05
     */
    private record WorkerThreadSnapshot(boolean virtual, String name) {
    }

    @Test
    void defersRegistrationUntilApplicationReadyAndUnregistersOnceOnClose() throws Exception {
        CountDownLatch registered = new CountDownLatch(1);
        CountDownLatch callbackFlushed = new CountDownLatch(1);
        CountDownLatch removed = new CountDownLatch(1);
        AtomicInteger removalCount = new AtomicInteger();
        CopyOnWriteArrayList<String> registeredBodies = new CopyOnWriteArrayList<>();
        CopyOnWriteArrayList<String> callbackBodies = new CopyOnWriteArrayList<>();

        // 启动前写入一条遗留失败回调，验证应用就绪时自动补发并清理持久化文件
        PanovaJobFileCallbackStore preExistingStore = new PanovaJobFileCallbackStore(logDirectory.toString());
        preExistingStore.initDirectories();
        preExistingStore.save(new JobCallbackItemPayload(777L, 1_700_000_000_000L, 200, "recovered"));

        HttpServer admin = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        admin.createContext("/job-admin/api/", exchange -> {
            try (exchange) {
                String body = new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8);
                byte[] resp = "{\"code\":200,\"msg\":null,\"data\":null}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, resp.length);
                exchange.getResponseBody().write(resp);
                if (exchange.getRequestURI().getPath().endsWith("/registryRemove")) {
                    removalCount.incrementAndGet();
                    removed.countDown();
                } else if (exchange.getRequestURI().getPath().endsWith("/registry")) {
                    registeredBodies.add(body);
                    registered.countDown();
                } else if (exchange.getRequestURI().getPath().endsWith("/callback")) {
                    callbackBodies.add(body);
                    callbackFlushed.countDown();
                }
            }
        });
        admin.start();
        try {
            new ApplicationContextRunner()
                .withConfiguration(AutoConfigurations.of(PanovaJobAutoConfiguration.class))
                .withUserConfiguration(SampleHandlerConfiguration.class)
                .withPropertyValues(
                    "panova.job.executor.enabled=true",
                    "panova.job.executor.admin-addresses=http://127.0.0.1:%d/job-admin".formatted(admin.getAddress().getPort()),
                    "panova.job.executor.access-token=executor-token",
                    "panova.job.executor.ip=127.0.0.1",
                    "panova.job.executor.port=18080",
                    "panova.job.executor.log-path=%s".formatted(logDirectory))
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    PanovaJobRegistry registry = context.getBean(PanovaJobRegistry.class);
                    PanovaJobAutoConfiguration.PanovaJobExecutorLifecycle lifecycle =
                        context.getBean(PanovaJobAutoConfiguration.PanovaJobExecutorLifecycle.class);
                    assertThat(registry.handlerNames()).isEmpty();

                    var appContext = context.getSourceApplicationContext();
                    // 子上下文事件不得触发父上下文的执行器初始化
                    try (var child = new GenericApplicationContext()) {
                        child.setParent(appContext);
                        child.refresh();
                        child.publishEvent(new ApplicationReadyEvent(new SpringApplication(), new String[0],
                            child, Duration.ZERO));
                    }
                    assertThat(registry.handlerNames()).isEmpty();

                    var ready = new ApplicationReadyEvent(new SpringApplication(), new String[0],
                        appContext, Duration.ZERO);
                    context.publishEvent(ready);
                    assertThat(registered.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThat(callbackFlushed.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThat(callbackBodies).anyMatch(body -> body.contains("777") && body.contains("recovered"));
                    assertThat(context.getBean(PanovaJobCallbackStore.class).pendingCount()).isZero();
                    assertThat(registry.handlerNames()).containsExactly("readyFixtureJob");
                    assertThat(lifecycle.currentExecutorAddress())
                        .isEqualTo("http://127.0.0.1:18080/internal/job-executor");
                    assertThat(registeredBodies.getFirst())
                        .contains("http://127.0.0.1:18080/internal/job-executor");

                    // 停机事件触发注销并清空处理器映射，后续重复停机不再重复注销
                    context.publishEvent(new ContextClosedEvent(appContext));
                    assertThat(removed.await(5, TimeUnit.SECONDS)).isTrue();
                    assertThat(registry.handlerNames()).isEmpty();
                    lifecycle.stop();
                });
            assertThat(removalCount).hasValue(1);
        } finally {
            admin.stop(0);
        }
    }

    /**
     * 仅绑定配置属性的测试配置
     *
     * @since 1.0.0 - 2026-07-05
     */
    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(JobExecutorProperties.class)
    static class BindingOnlyConfiguration {
    }

    /**
     * 注册测试处理器 Bean
     *
     * @since 1.0.0 - 2026-07-05
     */
    @Configuration(proxyBeanMethods = false)
    static class SampleHandlerConfiguration {

        @PanovaJob("readyFixtureJob")
        void execute() {
            // 只验证就绪扫描与注册，不执行实际逻辑
        }
    }
}
