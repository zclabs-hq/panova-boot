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
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * PostgreSQL 日志表的分区和保留策略，不包含启用开关
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
@Validated
@ConfigurationProperties(prefix = "panova.plugins.log-storage-postgres")
public class PostgresLogStorageProperties {

    /**
     * 操作和登录默认不按分区删除
     *
     * @since 1.0.0 - 2026-05-16
     */
    private static final int KEEP_FOREVER = 0;

    /**
     * 数据变更默认保留最近 24 个自然月
     *
     * @since 1.0.0 - 2026-05-16
     */
    private static final int DATA_CHANGE_KEEP_PARTITIONS = 24;

    /**
     * 接口和异常默认保留最近 30 个自然日
     *
     * @since 1.0.0 - 2026-05-16
     */
    private static final int DIAGNOSTIC_KEEP_PARTITIONS = 30;

    /**
     * 各日志表分区与保留
     *
     * @since 1.0.0 - 2026-05-16
     */
    @Valid
    @NotNull
    private Tables tables = new Tables();

    /**
     * 分区预创建
     *
     * @since 1.0.0 - 2026-05-16
     */
    @Valid
    @NotNull
    private Partition partition = new Partition();

    /**
     * 五张日志表的分区与保留
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Getter
    @Setter
    public static class Tables {

        /**
         * 操作日志
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Valid
        @NotNull
        private TableSettings operation = new TableSettings(PartitionGranularity.MONTH, KEEP_FOREVER);

        /**
         * 数据变更
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Valid
        @NotNull
        private TableSettings dataChange = new TableSettings(PartitionGranularity.MONTH, DATA_CHANGE_KEEP_PARTITIONS);

        /**
         * 登录日志
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Valid
        @NotNull
        private TableSettings login = new TableSettings(PartitionGranularity.MONTH, KEEP_FOREVER);

        /**
         * 接口日志
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Valid
        @NotNull
        private TableSettings api = new TableSettings(PartitionGranularity.DAY, DIAGNOSTIC_KEEP_PARTITIONS);

        /**
         * 异常日志
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Valid
        @NotNull
        private TableSettings exception = new TableSettings(PartitionGranularity.DAY, DIAGNOSTIC_KEEP_PARTITIONS);

        /**
         * 取该日志类型的分区粒度与保留周期，分区补建和清理任务共用
         *
         * @param type 日志类型
         * @return {@link TableSettings} 分区粒度和保留周期数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-16
         */
        public TableSettings settingsOf(LogType type) {
            return switch (type) {
                case OPERATION -> operation;
                case DATA_CHANGE -> dataChange;
                case API -> api;
                case EXCEPTION -> exception;
                case LOGIN -> login;
            };
        }
    }

    /**
     * 单表分区粒度与保留周期数
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class TableSettings {

        /**
         * 分区粒度
         *
         * @since 1.0.0 - 2026-05-16
         */
        @NotNull
        private PartitionGranularity partition;

        /**
         * 保留最近 N 个自然周期，单位等于 {@link #partition}，0 表示永不删除
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Min(0)
        private int keepPartitions;
    }

    /**
     * 分区预创建数量
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    @Getter
    @Setter
    public static class Partition {

        /**
         * 日分区提前创建天数
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Min(1)
        private int createAheadDays = 3;

        /**
         * 月分区提前创建月数
         *
         * @since 1.0.0 - 2026-05-16
         */
        @Min(1)
        private int createAheadMonths = 3;
    }
}
