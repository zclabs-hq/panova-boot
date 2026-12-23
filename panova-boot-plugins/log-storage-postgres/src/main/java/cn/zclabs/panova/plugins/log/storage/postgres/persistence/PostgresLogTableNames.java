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

package cn.zclabs.panova.plugins.log.storage.postgres.persistence;

import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;

/**
 * 日志类型到 PostgreSQL 日志主表名的映射，只属于本实现，例如 {@code log_api}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-16
 */
public final class PostgresLogTableNames {

    private PostgresLogTableNames() {
    }

    /**
     * 日志类型对应的日志主表名
     *
     * @param type 日志类型
     * @return {@link String} 物理表名，如 {@code log_api}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-16
     */
    public static String tableName(LogType type) {
        return switch (type) {
            case OPERATION -> "log_operation";
            case DATA_CHANGE -> "log_data_change";
            case API -> "log_api";
            case EXCEPTION -> "log_exception";
            case LOGIN -> "log_login";
        };
    }
}
