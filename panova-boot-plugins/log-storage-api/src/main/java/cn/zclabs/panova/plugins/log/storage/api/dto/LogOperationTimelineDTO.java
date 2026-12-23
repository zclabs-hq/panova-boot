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

import cn.zclabs.panova.common.enums.OperationType;

import java.time.Instant;
import java.util.UUID;

/**
 * 单据时间线的一项：操作日志，或主表行未经系统的直接修改；JSON 文本保持存储形态
 *
 * @param id                操作日志 ID；直接修改为数据变更记录 ID
 * @param directChange      是否为直接修改
 * @param operationType     操作类型；直接修改按变更类型对应到创建、修改、删除
 * @param source            来源编码，对应 LogSource 落库文本
 * @param content           操作内容；直接修改为空
 * @param reason            操作原因或意见
 * @param occurredAt        操作记录时间
 * @param recordedAt        日志记录生成时间
 * @param actorName         操作人姓名
 * @param effectiveUserName 代入时被代入成员的姓名；未代入或直接修改为空
 * @param traceId           执行链路标识
 * @param extra             操作附加数据 JSON 文本；直接修改为空对象
 * @param changes           直接修改的变化明细 JSON 数组文本；操作日志为空
 * @param tableName         直接修改对应的物理表名；操作日志为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperationTimelineDTO(
    UUID id,
    boolean directChange,
    OperationType operationType,
    String source,
    String content,
    String reason,
    Instant occurredAt,
    Instant recordedAt,
    String actorName,
    String effectiveUserName,
    String traceId,
    String extra,
    String changes,
    String tableName) {
}
