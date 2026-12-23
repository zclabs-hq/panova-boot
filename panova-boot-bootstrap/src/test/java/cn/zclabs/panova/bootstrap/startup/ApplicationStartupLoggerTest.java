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

package cn.zclabs.panova.bootstrap.startup;

import cn.zclabs.panova.common.constants.Chars;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.boot.tomcat.servlet.TomcatServletWebServerFactory;
import org.springframework.boot.web.server.servlet.context.ServletWebServerApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.Environment;

import java.net.InetAddress;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * 隔离 Web 容器验证启动摘要，不装配数据库、Redis 或业务插件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
@ExtendWith(OutputCaptureExtension.class)
class ApplicationStartupLoggerTest {

    @Test
    void logsDefaultProfileAndActualRandomPort(CapturedOutput output) {
        try (var context = application().run()) {
            int port = ((ServletWebServerApplicationContext) context).getWebServer().getPort();
            assertThat(port).isPositive();
            assertThat(output.getOut()).contains("应用启动完成，应用名称=startup-test，运行环境=local，监听端口=%d，上下文路径=/，启动耗时="
                .formatted(port));
            assertThat(output.getOut()).doesNotContain("监听端口=0，");
            assertThat(output.getOut()).doesNotContain("[]");
        }
    }

    @Test
    void logsExplicitProfilesAndActualContextPath(CapturedOutput output) {
        try (var context = application().run("--spring.profiles.active=prod,qa", "--server.servlet.context-path=/panova")) {
            assertThat(context.getEnvironment().getActiveProfiles()).containsExactly("prod", "qa");
            assertThat(output.getOut()).contains("运行环境=prod,qa，", "上下文路径=/panova，");
        }
    }

    @Test
    void doesNotLogSuccessWhenStartupRunnerFails(CapturedOutput output) {
        assertThatThrownBy(() -> application().run("--test.fail-startup=true"))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("startup check failed");
        assertThat(output.getAll()).doesNotContain("应用启动完成，");
    }

    /**
     * 通过独立配置源启动最小 Web 应用，避免读取项目的外部服务配置
     *
     * @return {@link SpringApplication} 无业务依赖的测试启动器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private SpringApplication application() {
        SpringApplication application = new SpringApplication(TestConfiguration.class);
        application.setWebApplicationType(WebApplicationType.SERVLET);
        application.setRegisterShutdownHook(false);
        application.setDefaultProperties(Map.of(
            "spring.config.location", "optional:classpath:/startup-logger-test.yaml",
            "spring.application.name", "startup-test",
            "spring.profiles.default", "local",
            "server.port", Chars.ZERO));
        return application;
    }

    /**
     * 只注册 WebServer、启动日志和用于模拟失败的启动检查
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @Configuration(proxyBeanMethods = false)
    @Import(ApplicationStartupLogger.class)
    static class TestConfiguration {

        @Bean
        TomcatServletWebServerFactory webServerFactory(Environment environment) {
            var factory = new TomcatServletWebServerFactory(0);
            factory.setAddress(InetAddress.getLoopbackAddress());
            factory.setContextPath(environment.getProperty("server.servlet.context-path", Chars.EMPTY));
            return factory;
        }

        @Bean
        ApplicationRunner startupCheck(Environment environment) {
            return arguments -> {
                if (environment.getProperty("test.fail-startup", Boolean.class, false)) {
                    throw new IllegalStateException("startup check failed");
                }
            };
        }
    }
}
