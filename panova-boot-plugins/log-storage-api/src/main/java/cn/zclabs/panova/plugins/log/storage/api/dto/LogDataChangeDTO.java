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

import java.time.Instant;
import java.util.UUID;

/**
 * 数据变更存储记录，供 log-core 转领域对象；JSON 文本保持存储形态
 *
 * @param id            记录主键，由触发器 uuidv7() 生成，不为空
 * @param occurredAt    触发器取上下文 occurredAt，缺省为 clock_timestamp()
 * @param recordedAt    触发器 clock_timestamp()，与业务 DML 同事务；不是 Java 组装日志时的 Instant.now()
 * @param traceId       请求或任务追踪标识，可空
 * @param tenantId      归属租户；空表示平台侧或尚未绑定租户
 * @param actorId       真实操作人；无登录上下文时可空
 * @param actorName     操作人姓名或账号，可空
 * @param source        来源编码，对应 LogSource 落库文本
 * @param clientIp      来源 IP，库列 INET 可空；触发器取上下文；非法或不存在则为空
 * @param clientRegion  触发器写入的上下文归属地，库列可空，不保证空串
 * @param tableName     被变更的物理表名，不为空
 * @param rowId         被变更行的主键文本，不为空
 * @param changeKind    变更种类 INSERT/UPDATE/DELETE
 * @param changedFields 变更列名，对应 TEXT[]，不为空
 * @param changes       JSONB 数组文本，含字段名及前后值或遮罩信息，不为空
 * @param context       附加上下文 JSON 文本，不为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogDataChangeDTO(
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
    String context) {
}
