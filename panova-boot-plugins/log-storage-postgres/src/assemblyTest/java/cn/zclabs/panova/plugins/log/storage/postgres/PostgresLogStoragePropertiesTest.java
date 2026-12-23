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

package cn.zclabs.panova.plugins.log.storage.postgres;

import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import cn.zclabs.panova.plugins.log.storage.postgres.enums.PartitionGranularity;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 分区粒度和保留分区数的 Java 默认值、按日志类型取表配置、插件前缀下的绑定，以及 0 / 负数边界
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-17
 */
class PostgresLogStoragePropertiesTest {

    @Test
    void javaDefaultsKeepBusinessLogsAndRotateDiagnostics() {
        PostgresLogStorageProperties properties = new PostgresLogStorageProperties();
        assertEquals(PartitionGranularity.MONTH, properties.getTables().getOperation().getPartition());
        assertEquals(0, properties.getTables().getOperation().getKeepPartitions());
        assertEquals(PartitionGranularity.MONTH, properties.getTables().getLogin().getPartition());
        assertEquals(0, properties.getTables().getLogin().getKeepPartitions());
        assertEquals(PartitionGranularity.MONTH, properties.getTables().getDataChange().getPartition());
        assertEquals(24, properties.getTables().getDataChange().getKeepPartitions());
        assertEquals(PartitionGranularity.DAY, properties.getTables().getApi().getPartition());
        assertEquals(30, properties.getTables().getApi().getKeepPartitions());
        assertEquals(PartitionGranularity.DAY, properties.getTables().getException().getPartition());
        assertEquals(30, properties.getTables().getException().getKeepPartitions());
        assertEquals(3, properties.getPartition().getCreateAheadDays());
        assertEquals(3, properties.getPartition().getCreateAheadMonths());
    }

    @Test
    void settingsOfReadsLiveTableSettingsForEveryLogType() {
        PostgresLogStorageProperties.Tables tables = new PostgresLogStorageProperties().getTables();

        assertEquals(5, LogType.values().length);
        assertSame(tables.getOperation(), tables.settingsOf(LogType.OPERATION));
        assertSame(tables.getDataChange(), tables.settingsOf(LogType.DATA_CHANGE));
        assertSame(tables.getApi(), tables.settingsOf(LogType.API));
        assertSame(tables.getException(), tables.settingsOf(LogType.EXCEPTION));
        assertSame(tables.getLogin(), tables.settingsOf(LogType.LOGIN));

        tables.getOperation().setKeepPartitions(3);
        assertEquals(3, tables.settingsOf(LogType.OPERATION).getKeepPartitions());

        PostgresLogStorageProperties.TableSettings replaced =
            new PostgresLogStorageProperties.TableSettings(PartitionGranularity.DAY, 5);
        tables.setApi(replaced);
        assertSame(replaced, tables.settingsOf(LogType.API));
    }

    @Test
    void keepZeroIsValidAndNegativeIsRejected() {
        try (ValidatorFactory factory = Validation.buildDefaultValidatorFactory()) {
            Validator validator = factory.getValidator();
            assertTrue(validator.validate(
                new PostgresLogStorageProperties.TableSettings(PartitionGranularity.DAY, 0)).isEmpty());
            assertFalse(validator.validate(
                new PostgresLogStorageProperties.TableSettings(PartitionGranularity.DAY, -1)).isEmpty());
        }
    }

    @Test
    void bindsKeepPartitionsUnderThePluginPrefix() {
        new ApplicationContextRunner().withUserConfiguration(BindingConfiguration.class)
            .withPropertyValues("panova.plugins.log-storage-postgres.tables.api.keep-partitions=0",
                "panova.plugins.log-storage-postgres.tables.data-change.keep-partitions=10")
            .run(context -> {
                assertThat(context).hasNotFailed();
                PostgresLogStorageProperties properties = context.getBean(PostgresLogStorageProperties.class);
                assertEquals(0, properties.getTables().getApi().getKeepPartitions());
                assertEquals(10, properties.getTables().getDataChange().getKeepPartitions());
                assertEquals(30, properties.getTables().getException().getKeepPartitions());
            });
    }

    @Test
    void rejectsNegativeKeepPartitionsDuringSpringBinding() {
        new ApplicationContextRunner().withUserConfiguration(BindingConfiguration.class)
            .withPropertyValues("panova.plugins.log-storage-postgres.tables.api.keep-partitions=-1")
            .run(context -> assertThat(context).hasFailed());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(PostgresLogStorageProperties.class)
    static class BindingConfiguration {
    }
}
