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

package cn.zclabs.panova.modules.system.infrastructure.capability;

import cn.zclabs.panova.common.core.PluginDriver;
import cn.zclabs.panova.modules.log.controller.LogLoginController;
import cn.zclabs.panova.modules.sales.controller.SalesOrderController;
import cn.zclabs.panova.modules.system.controller.SysSettingRuntimeController;
import cn.zclabs.panova.plugins.file.storage.api.FileStorageDriver;
import cn.zclabs.panova.plugins.message.channel.api.MessageChannelDriver;
import cn.zclabs.panova.plugins.oauth.login.api.OAuthLoginDriver;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.support.RootBeanDefinition;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.support.GenericApplicationContext;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.CALLS_REAL_METHODS;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

/**
 * 验证 {@link CapabilityRegistry} 收集可选业务模块与已启用插件时的过滤、去重和排序
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class CapabilityRegistryTest {

    @Test
    void collectsOptionalBusinessModulesAndExcludesSystemAndApiContracts() {
        GenericApplicationContext minimalContext = new GenericApplicationContext();
        registerLazyBean(minimalContext, "sysSettingRuntimeController", SysSettingRuntimeController.class);
        registerLazyBean(minimalContext, "approvalApi", cn.zclabs.panova.modules.system.api.approval.SysApprovalApi.class);
        minimalContext.refresh();

        CapabilityRegistry minimalRegistry = new CapabilityRegistry(minimalContext);
        assertThat(minimalRegistry.modules()).isEmpty();
        assertThat(minimalRegistry.hasModule("system")).isFalse();
        assertThat(minimalRegistry.hasModule("workflow")).isFalse();
        assertThat(minimalRegistry.hasModule(null)).isFalse();
        assertThat(minimalRegistry.hasModule(" ")).isFalse();

        GenericApplicationContext fullContext = new GenericApplicationContext();
        registerLazyBean(fullContext, "sysSettingRuntimeController", SysSettingRuntimeController.class);
        registerLazyBean(fullContext, "salesOrderController", SalesOrderController.class);
        registerLazyBean(fullContext, "logLoginController", LogLoginController.class);
        fullContext.refresh();

        CapabilityRegistry fullRegistry = new CapabilityRegistry(fullContext);
        assertThat(fullRegistry.modules())
            .containsExactly("log", "sales")
            .isSorted();
        assertThat(fullRegistry.hasModule("job")).isFalse();
        assertThat(fullRegistry.hasModule("system")).isFalse();
    }

    @Test
    void collectsEnabledPluginsFromAutoConfigurationsAndDriverBeansWithoutDisabledOnes() {
        ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(
                EnabledJobBridgePluginStubConfiguration.class,
                EnabledSamplePluginStubConfiguration.class,
                DisabledSamplePluginStubConfiguration.class))
            .withUserConfiguration(DriverFallbackTestConfiguration.class)
            .withBean(CapabilityRegistry.class)
            .withPropertyValues(
                "panova.plugins.job-bridge.enabled=true",
                "panova.plugins.sample-enabled.enabled=true",
                "panova.plugins.sample-disabled.enabled=false");

        runner.run(context -> {
            CapabilityRegistry registry = context.getBean(CapabilityRegistry.class);
            List<String> plugins = registry.plugins();

            assertThat(plugins)
                .containsExactly(
                    "custom-demo",
                    "file-storage-local",
                    "job-bridge",
                    "message-channel-smtp",
                    "oauth-login-sample",
                    "sample-enabled")
                .isSorted();
            assertThat(registry.hasPlugin("custom-demo")).isTrue();
            assertThat(registry.hasPlugin("job-bridge")).isTrue();
            assertThat(registry.hasPlugin("sample-enabled")).isTrue();
            assertThat(registry.hasPlugin("sample-disabled")).isFalse();
            assertThat(registry.hasPlugin(null)).isFalse();
            assertThat(registry.hasPlugin("")).isFalse();
        });
    }

    @Test
    void defaultPluginIdReturnsEmptyWhenProviderIsNullOrBlank() {
        FileStorageDriver fileStorageDriver = mock(FileStorageDriver.class, CALLS_REAL_METHODS);
        MessageChannelDriver messageChannelDriver = mock(MessageChannelDriver.class, CALLS_REAL_METHODS);
        OAuthLoginDriver oauthLoginDriver = mock(OAuthLoginDriver.class, CALLS_REAL_METHODS);

        assertThat(fileStorageDriver.pluginId()).isEmpty();
        assertThat(messageChannelDriver.pluginId()).isEmpty();
        assertThat(oauthLoginDriver.pluginId()).isEmpty();

        doReturn("  ").when(fileStorageDriver).provider();
        doReturn("").when(messageChannelDriver).provider();
        doReturn(" ").when(oauthLoginDriver).provider();

        assertThat(fileStorageDriver.pluginId()).isEmpty();
        assertThat(messageChannelDriver.pluginId()).isEmpty();
        assertThat(oauthLoginDriver.pluginId()).isEmpty();
    }

    private void registerLazyBean(GenericApplicationContext context, String beanName, Class<?> beanClass) {
        RootBeanDefinition definition = new RootBeanDefinition(beanClass);
        definition.setLazyInit(true);
        context.registerBeanDefinition(beanName, definition);
    }

    /**
     * 模拟已启用的任务调度桥接插件自动配置
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @AutoConfiguration
    @ConditionalOnProperty(prefix = "panova.plugins.job-bridge", name = "enabled", havingValue = "true")
    static class EnabledJobBridgePluginStubConfiguration {
    }

    /**
     * 模拟已启用的示例插件自动配置
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @AutoConfiguration
    @ConditionalOnProperty(prefix = "panova.plugins.sample-enabled", name = "enabled", havingValue = "true")
    static class EnabledSamplePluginStubConfiguration {
    }

    /**
     * 模拟未启用的示例插件自动配置
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @AutoConfiguration
    @ConditionalOnProperty(prefix = "panova.plugins.sample-disabled", name = "enabled", havingValue = "true")
    static class DisabledSamplePluginStubConfiguration {
    }

    /**
     * 注册直接暴露的驱动 Bean，验证驱动接口补充识别和重复标识去重
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @Configuration(proxyBeanMethods = false)
    static class DriverFallbackTestConfiguration {

        @Bean
        FileStorageDriver localFileStorageDriver() {
            FileStorageDriver driver = mock(FileStorageDriver.class, CALLS_REAL_METHODS);
            doReturn("local").when(driver).provider();
            return driver;
        }

        @Bean
        MessageChannelDriver smtpMessageChannelDriver() {
            MessageChannelDriver driver = mock(MessageChannelDriver.class, CALLS_REAL_METHODS);
            doReturn("smtp").when(driver).provider();
            return driver;
        }

        @Bean
        OAuthLoginDriver sampleOAuthDriver() {
            OAuthLoginDriver driver = mock(OAuthLoginDriver.class, CALLS_REAL_METHODS);
            doReturn("sample").when(driver).provider();
            return driver;
        }

        @Bean
        PluginDriver customPluginDriver() {
            return new PluginDriver() {
                @Override
                public String provider() {
                    return "demo";
                }

                @Override
                public String pluginId() {
                    return "custom-demo";
                }
            };
        }

        @Bean
        FileStorageDriver blankProviderFileStorageDriver() {
            FileStorageDriver driver = mock(FileStorageDriver.class, CALLS_REAL_METHODS);
            doReturn(" ").when(driver).provider();
            return driver;
        }
    }
}
