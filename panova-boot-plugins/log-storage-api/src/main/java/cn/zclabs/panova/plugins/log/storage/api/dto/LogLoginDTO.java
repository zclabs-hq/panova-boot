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
 * 登录日志存储记录，供 log-core 转领域对象；JSON 文本保持存储形态
 *
 * @param id                     记录主键，由 Java 采集端生成的 UUID，不为空
 * @param occurredAt             调用方传入的事件时间，UTC Instant，不为空
 * @param recordedAt             组装日志公共信息时的 Instant.now()，也是分区键；不是 JDBC 提交时刻
 * @param traceId                请求或任务追踪标识，可空
 * @param tenantId               归属租户；空表示平台后台或尚未绑定租户
 * @param actorId                真实操作人；无登录上下文时可空
 * @param actorName              操作人姓名或账号，可空
 * @param source                 来源编码，对应 LogSource 落库文本
 * @param clientIp               来源 IP，库列 INET 可空；取不到 IP 时为 null，其余按 INET 类型绑定，非法值会失败
 * @param clientRegion           IP 归属地，库列可空，不保证空串
 * @param sessionId              会话标识，可空
 * @param userId                 登录用户主键，可空
 * @param account                登录账号，可空
 * @param action                 登录动作编码，不为空
 * @param result                 结果编码，对应 LogResult 落库文本，不为空
 * @param errorCode              错误码，可空
 * @param userAgent              客户端 User-Agent，可空
 * @param loginDevice            登录设备，可空
 * @param impersonationSessionId 代入会话标识，非代入可空
 * @param context                附加上下文 JSON 文本，不为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
public record LogLoginDTO(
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
    Long sessionId,
    Long userId,
    String account,
    String action,
    String result,
    String errorCode,
    String userAgent,
    String loginDevice,
    Long impersonationSessionId,
    String context) {
}
