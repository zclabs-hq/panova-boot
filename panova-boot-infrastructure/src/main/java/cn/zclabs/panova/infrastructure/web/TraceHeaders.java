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

package cn.zclabs.panova.infrastructure.web;

/**
 * 链路追踪使用的 HTTP 头名称，过滤器、日志采集和配置默认值共用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public final class TraceHeaders {

    /**
     * 请求和响应中携带 traceId 的头
     */
    public static final String TRACE_ID = "X-Trace-Id";

    /**
     * 上游代理写入共享密钥的头，用于判断入站 traceId 是否可信，不能写进日志
     */
    public static final String TRACE_SOURCE = "X-Trace-Source";

    private TraceHeaders() {
    }
}
