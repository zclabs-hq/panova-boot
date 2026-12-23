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

import java.time.Instant;

/**
 * traceId 来源不可信的告警内容，在请求线程中取值；不含密钥、{@code X-Trace-Source} 的值和其他请求头
 *
 * @param remoteAddr  来源地址，即 {@code HttpServletRequest#getRemoteAddr()}；开启转发头解析时为解析后的客户端地址
 * @param requestPath 请求方法与路径，不含查询参数
 * @param occurredAt  发生时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-30
 */
public record UntrustedTraceSourceAlarm(
    String remoteAddr,
    String requestPath,
    Instant occurredAt) {
}
