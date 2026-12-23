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

package cn.zclabs.panova.infrastructure.lock;

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.transaction.BizTransactional;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.EnableAspectJAutoProxy;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.EnableTransactionManagement;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.io.Serial;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 同一方法同时声明分布式锁和事务时，锁必须包住事务：先拿锁再开事务，事务提交后才释放锁
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class DistributedLockAspectOrderTest {

    @Test
    void lockWrapsTransaction() {
        List<String> events = new CopyOnWriteArrayList<>();
        RedisClient redisClient = mock(RedisClient.class);
        when(redisClient.setIfAbsent(anyString(), anyString(), any(Duration.class))).thenAnswer(invocation -> {
            events.add("lock");
            return true;
        });
        when(redisClient.deleteIfValueEquals(anyString(), anyString())).thenAnswer(invocation -> {
            events.add("unlock");
            return true;
        });

        new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class)
            .withBean(RedisClient.class, () -> redisClient)
            .withBean("events", List.class, () -> events)
            .run(context -> {
                context.getBean(LockedService.class).run();
                assertEquals(List.of("lock", "begin", "body", "commit", "unlock"), events);
            });
    }

    /**
     * 与 Spring Boot 默认一致：AspectJ 自动代理和事务代理都用类代理，事务切面使用默认顺序
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    @Configuration(proxyBeanMethods = false)
    @EnableAspectJAutoProxy(proxyTargetClass = true)
    @EnableTransactionManagement(proxyTargetClass = true)
    static class TestConfig {

        @Bean
        DistributedLockAspect distributedLockAspect(RedisClient redisClient) {
            return new DistributedLockAspect(redisClient);
        }

        @Bean
        RecordingTransactionManager transactionManager(List<String> events) {
            return new RecordingTransactionManager(events);
        }

        @Bean
        LockedService lockedService(List<String> events) {
            return new LockedService(events);
        }
    }

    /**
     * 只记录开启、提交和回滚顺序的事务管理器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    static class RecordingTransactionManager extends AbstractPlatformTransactionManager {

            @Serial
        private static final long serialVersionUID = -6925769125326239613L;

        /**
         * 与锁和业务方法共用的事件列表，用于核对事务执行顺序
         */
        private final transient List<String> events;

        RecordingTransactionManager(List<String> events) {
            this.events = events;
        }

        @Override
        protected Object doGetTransaction() {
            return new Object();
        }

        @Override
        protected void doBegin(Object transaction, TransactionDefinition definition) {
            events.add("begin");
        }

        @Override
        protected void doCommit(DefaultTransactionStatus status) {
            events.add("commit");
        }

        @Override
        protected void doRollback(DefaultTransactionStatus status) {
            events.add("rollback");
        }
    }

    /**
     * 测试服务，方法同时声明分布式锁和事务
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-25
     */
    static class LockedService {

        /**
         * 与锁和事务管理器共用的事件列表，记录业务方法的执行位置
         */
        private final List<String> events;

        LockedService(List<String> events) {
            this.events = events;
        }

        /**
         * 记录业务方法执行，供测试确认它位于加锁和事务提交之间
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-25
         */
        @DistributedLock(key = "'order-test'")
        @BizTransactional
        public void run() {
            events.add("body");
        }
    }
}
