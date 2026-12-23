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

package cn.zclabs.panova.infrastructure.log.capture;

/**
 * 接口日志的记录方式，由 {@link ApiLog} 声明
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
public enum ApiLogMode {

    /**
     * 完整记录接口日志，含请求与响应正文；未声明 {@link ApiLog} 的接口按此处理
     */
    FULL,

    /**
     * 照常记录调用人、接口、状态码和耗时，不采集请求与响应正文；适合响应体积大、正文排查价值低的读取接口
     */
    NO_BODY,

    /**
     * 成功或客户端主动断开时不写接口日志，返回 4xx、5xx 或抛出异常时照常完整记录；适合心跳、轮询这类高频后台请求
     */
    FAILURE_ONLY
}
