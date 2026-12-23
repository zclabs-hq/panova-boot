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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;

import cn.zclabs.panova.infrastructure.cache.RedisClient;
import cn.zclabs.panova.infrastructure.security.secret.SecretCipher;
import cn.zclabs.panova.infrastructure.security.session.UserContextCache;
import cn.zclabs.panova.infrastructure.security.session.UserContextSettingProvider;
import cn.zclabs.panova.modules.system.application.assembler.SysSettingAssembler;
import cn.zclabs.panova.modules.system.domain.repository.SysFileRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysSettingValueRepository;
import cn.zclabs.panova.modules.system.infrastructure.cache.SettingViewCache;
import cn.zclabs.panova.modules.system.infrastructure.capability.CapabilityRegistry;
import cn.zclabs.panova.modules.system.infrastructure.oauth.OAuthLoginRegistry;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.RETURNS_MOCKS;
import static org.mockito.Mockito.mock;

/**
 * 用真实缓存和设置服务装配最小上下文，确认构造期不会去取用户上下文缓存
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-08
 */
class SysTimeZoneContextAssemblyTest {

    /**
     * 关闭循环引用后仍能创建三个真实对象，且不连接 Redis 或数据库
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-08
     */
    @Test
    void assemblesWithoutConstructorCycle() {
        try (AnnotationConfigApplicationContext context = new AnnotationConfigApplicationContext()) {
            context.setAllowCircularReferences(false);
            context.register(AssemblyConfiguration.class);
            context.refresh();

            SysSettingValueService settings = context.getBean(SysSettingValueService.class);
            UserContextCache cache = context.getBean(UserContextCache.class);
            assertSame(settings, context.getBean(UserContextSettingProvider.class));
            assertSame(cache, context.getBeanProvider(UserContextCache.class).getObject());
            assertNotNull(settings);
        }
    }

    /**
     * 只登记这条链上的三个真实类，仓储、Redis 和校验器全部用测试替身
     * @since 1.0.0 - 2026-03-08
     */
    @Configuration
    @Import({SysSettingValueService.class, UserContextCache.class, SettingViewCache.class})
    static class AssemblyConfiguration {

        /**
         * @return {@link OperationLogRecorder} 不写日志存储的替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        OperationLogRecorder operationLogRecorder() {
            return mock(OperationLogRecorder.class, RETURNS_MOCKS);
        }

        /**
         * @return {@link SysSettingValueRepository} 不访问数据库的仓储替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        SysSettingValueRepository sysSettingValueRepository() {
            return mock(SysSettingValueRepository.class);
        }

        /**
         * @return {@link SysFileRepository} 不访问文件表的仓储替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        SysFileRepository sysFileRepository() {
            return mock(SysFileRepository.class);
        }

        /**
         * @return {@link SysSettingDefinitionService} 不读设置定义表的服务替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        SysSettingDefinitionService sysSettingDefinitionService() {
            return mock(SysSettingDefinitionService.class);
        }

        /**
         * @return {@link SysSettingAssembler} 不参与本次装配断言的转换替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        SysSettingAssembler sysSettingAssembler() {
            return mock(SysSettingAssembler.class);
        }

        /**
         * @return {@link Validator} 不执行约束的校验替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        Validator validator() {
            return mock(Validator.class);
        }

        /**
         * @return {@link OAuthLoginRegistry} 不登记扫码驱动的替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-29
         */
        @Bean
        OAuthLoginRegistry oauthLoginRegistry() {
            return mock(OAuthLoginRegistry.class);
        }

        /**
         * @return {@link SecretCipher} 不读取主密钥的加解密替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        SecretCipher secretCipher() {
            return mock(SecretCipher.class);
        }

        /**
         * @return {@link RedisClient} 不连接 Redis 的客户端替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        RedisClient redisClient() {
            return mock(RedisClient.class);
        }

        /**
         * @return {@link CapabilityRegistry} 不读取应用容器的替身
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-08
         */
        @Bean
        CapabilityRegistry capabilityRegistry() {
            return mock(CapabilityRegistry.class);
        }
    }
}
