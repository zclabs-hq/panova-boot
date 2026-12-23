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

package cn.zclabs.panova.modules.log.controller.vo.history;

import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 触发操作的接口请求摘要；接口日志过期后只保留时间和来自数据变更的客户端 IP
 *
 * @param method       HTTP 方法，接口日志过期时为空
 * @param route        匹配的接口路由，接口日志过期时为空
 * @param httpStatus   HTTP 状态码，接口日志过期时为空
 * @param result       接口调用结果，接口日志过期时为空
 * @param durationMs   请求处理耗时，单位毫秒，接口日志过期时为空
 * @param clientIp     客户端 IP；接口日志过期时取同一请求对本单据的数据变更，附件类操作为空
 * @param clientRegion IP 归属地，取值来源同 clientIp
 * @param occurredAt   请求结束时间；接口日志过期时为操作发生时间
 * @param expired      接口日志是否已过保留期
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Builder
public record LogOperationRequestVO(String method, String route, Integer httpStatus, String result, Integer durationMs,
                                    String clientIp, String clientRegion, Instant occurredAt, boolean expired)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = -3337981661329081968L;
}
