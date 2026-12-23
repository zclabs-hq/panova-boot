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

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.UUID;

/**
 * 数据变更日志领域对象
 *
 * @param id            主键
 * @param occurredAt    事件发生时间
 * @param recordedAt    形成记录时间
 * @param traceId       追踪标识
 * @param tenantId      租户
 * @param actorId       操作人
 * @param actorName     操作人姓名
 * @param source        来源
 * @param clientIp      来源 IP
 * @param clientRegion  IP 归属地
 * @param tableName     物理表名
 * @param rowId         主键文本
 * @param changeKind    变更类型
 * @param changedFields 变化列名
 * @param changes       变化明细
 * @param context       上下文
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogDataChange(
    UUID id,
    Instant occurredAt,
    Instant recordedAt,
    String traceId,
    Long tenantId,
    Long actorId,
    String actorName,
    String source,
    String clientIp,
    String clientRegion,
    String tableName,
    String rowId,
    String changeKind,
    String[] changedFields,
    String changes,
    String context) implements Serializable {

    @Serial
    private static final long serialVersionUID = 854632023374988297L;

}
