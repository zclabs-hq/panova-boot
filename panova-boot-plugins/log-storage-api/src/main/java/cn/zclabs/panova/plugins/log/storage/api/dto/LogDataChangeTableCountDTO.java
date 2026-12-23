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

package cn.zclabs.panova.plugins.log.storage.api.dto;

/**
 * 同一追踪标识下某张表变更的行数
 *
 * @param traceId   追踪标识
 * @param tableName 物理表名
 * @param rowCount  变更的不同行数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogDataChangeTableCountDTO(String traceId, String tableName, long rowCount) {
}
