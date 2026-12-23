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
 * 异常日志存储记录，供 log-core 转领域对象；JSON 文本保持存储形态
 *
 * @param id             记录主键，由 Java 采集端生成的 UUID，不为空
 * @param occurredAt     调用方传入的事件时间，UTC Instant，不为空
 * @param recordedAt     组装日志公共信息时的 Instant.now()，也是分区键；不是 JDBC 提交时刻
 * @param traceId        请求或任务追踪标识，可空
 * @param tenantId       归属租户；空表示平台后台或尚未绑定租户
 * @param actorId        真实操作人；无登录上下文时可空
 * @param actorName      操作人姓名或账号，可空
 * @param source         来源编码，对应 LogSource 落库文本
 * @param clientIp       来源 IP，库列 INET 可空；取不到 IP 时为 null，其余按 INET 类型绑定，非法值会失败
 * @param clientRegion   IP 归属地，库列可空，不保证空串
 * @param module         业务模块名，不为空
 * @param exceptionType  异常分类编码，不为空
 * @param errorCode      错误码，可空
 * @param exceptionClass 异常类名，不为空
 * @param rootClass      根因异常类名，可空
 * @param message        异常消息，不为空
 * @param stackTrace     堆栈文本，可空
 * @param fingerprint    问题指纹，SHA-256 十六进制，不为空；聚合键是 fingerprint、exception_type、exception_class、module
 * @param context        附加上下文 JSON 文本，不为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogExceptionDTO(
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
    String module,
    String exceptionType,
    String errorCode,
    String exceptionClass,
    String rootClass,
    String message,
    String stackTrace,
    String fingerprint,
    String context) {
}
