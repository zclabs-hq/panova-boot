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

package cn.zclabs.panova.modules.log.domain.entity;

import cn.zclabs.panova.common.enums.OperationType;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * 操作日志领域对象
 *
 * @param id            日志 ID
 * @param bizId         业务对象 ID
 * @param bizNo         业务单号
 * @param operationType 操作类型编码，取值见 OperationType
 * @param content       操作内容
 * @param reason        操作原因或意见
 * @param occurredAt    操作记录时间
 * @param recordedAt    日志记录生成时间
 * @param actorId       操作人 ID
 * @param actorName     操作人姓名
 * @param tenantId      所属租户 ID，为空表示平台日志
 * @param source        执行来源
 * @param traceId       执行链路标识
 * @param apiLogId      关联的入站接口日志 ID
 * @param context       执行上下文
 * @param extra         操作附加数据 JSON 文本
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public record LogOperation(
    UUID id,
    String bizId,
    String bizNo,
    OperationType operationType,
    String content,
    String reason,
    Instant occurredAt,
    Instant recordedAt,
    Long actorId,
    String actorName,
    Long tenantId,
    String source,
    String traceId,
    UUID apiLogId,
    String context,
    String extra) implements Serializable {

    @Serial
    private static final long serialVersionUID = -8941628865898385488L;

}
