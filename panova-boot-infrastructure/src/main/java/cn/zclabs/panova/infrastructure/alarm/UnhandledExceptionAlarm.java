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

package cn.zclabs.panova.infrastructure.alarm;

import lombok.Builder;

import java.time.Instant;

/**
 * 未处理异常的告警内容，在请求线程中取值，异步告警时不再读取请求上下文
 * 不含请求体、查询参数、请求头和堆栈；实例标识由告警实现读取 {@code LogInstance}
 *
 * @param fingerprint    问题指纹，与日志中心的异常分组一致
 * @param exceptionClass 异常类全名
 * @param message        脱敏、截断后的异常消息，可空
 * @param location       首个业务栈帧，没有时为异常类全名
 * @param requestPath    请求方法与路径，不含查询参数；没有请求上下文时为空
 * @param traceId        追踪标识，可空
 * @param occurredAt     发生时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-30
 */
@Builder
public record UnhandledExceptionAlarm(
    String fingerprint,
    String exceptionClass,
    String message,
    String location,
    String requestPath,
    String traceId,
    Instant occurredAt) {
}
