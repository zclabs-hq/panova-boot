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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence.dataobject;

import lombok.Getter;
import lombok.Setter;

/**
 * 按追踪标识和表聚合的数据变更行数，不对应单张表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
@Getter
@Setter
public class LogDataChangeTableCountDO {

    /**
     * 追踪标识
     */
    private String traceId;

    /**
     * 物理表名
     */
    private String tableName;

    /**
     * 变更的不同行数
     */
    private long rowCount;
}
