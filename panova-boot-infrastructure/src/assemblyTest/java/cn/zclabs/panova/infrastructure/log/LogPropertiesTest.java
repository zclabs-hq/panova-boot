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

package cn.zclabs.panova.infrastructure.log;

import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import java.util.EnumSet;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Java 默认的采集规则，以及只配置部分键时其余默认值保留
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class LogPropertiesTest {

    @Test
    void javaDefaultsCaptureAllTypes() {
        LogProperties properties = new LogProperties();
        assertEquals(EnumSet.allOf(LogExceptionType.class), properties.getCapture().getException().getIncludeTypes());
        assertTrue(properties.getHttp().getExcludedPathPrefixes().contains("/actuator/health"));
        assertTrue(properties.getCapture().getApi().getHeaderWhitelist().contains("Content-Type"));
        assertFalse(properties.getCapture().getApi().getHeaderWhitelist().contains("Authorization"));
    }

    @Test
    void bindingPreservesOmittedCaptureDefaults() {
        new ApplicationContextRunner().withUserConfiguration(BindingConfiguration.class)
            .withPropertyValues("panova.log.buffer.batch-size=100")
            .run(context -> {
                assertThat(context).hasNotFailed();
                LogProperties properties = context.getBean(LogProperties.class);
                assertEquals(100, properties.getBuffer().getBatchSize());
                assertEquals(EnumSet.allOf(LogExceptionType.class), properties.getCapture().getException().getIncludeTypes());
                assertEquals(65536, properties.getCapture().getApi().getRequestBodyMaxBytes());
                assertFalse(properties.getCapture().getApi().getHeaderWhitelist().contains("Cookie"));
            });
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(LogProperties.class)
    static class BindingConfiguration {
    }
}
