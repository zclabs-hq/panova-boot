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

package cn.zclabs.panova.plugins.log.storage.postgres.enums;

/**
 * 日志表分区粒度
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public enum PartitionGranularity {

    /**
     * 按天分区，子表名后缀 yyyyMMdd
     */
    DAY,

    /**
     * 按月分区，子表名后缀 yyyyMM
     */
    MONTH
}
