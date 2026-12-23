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
 * 接口日志领域对象
 *
 * @param actionName      接口名称
 * @param permissionCodes 接口权限码列表
 * @param context         执行上下文
 * @param id              主键
 * @param occurredAt      事件发生时间
 * @param recordedAt      形成记录时间
 * @param traceId         追踪标识
 * @param tenantId        租户
 * @param actorId         操作人
 * @param actorName       操作人姓名
 * @param source          来源
 * @param clientIp        来源 IP
 * @param clientRegion    IP 归属地
 * @param direction       方向
 * @param startedAt       开始时间
 * @param method          HTTP 方法
 * @param path            路径
 * @param route           路由模板
 * @param peer            对端
 * @param httpStatus      HTTP 状态
 * @param bizCode         业务码
 * @param result          结果
 * @param durationMs      耗时毫秒
 * @param requestHeaders  请求头
 * @param queryParams     查询参数
 * @param requestBody     请求正文
 * @param responseHeaders 响应头
 * @param responseBody    响应正文
 * @param capture         采集元数据
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
public record LogApi(
    UUID id,
    String actionName,
    java.util.List<String> permissionCodes,
    Instant occurredAt,
    Instant recordedAt,
    String traceId,
    Long tenantId,
    Long actorId,
    String actorName,
    String source,
    String clientIp,
    String clientRegion,
    String direction,
    Instant startedAt,
    String method,
    String path,
    String route,
    String peer,
    Integer httpStatus,
    String bizCode,
    String result,
    Integer durationMs,
    String requestHeaders,
    String queryParams,
    String requestBody,
    String responseHeaders,
    String responseBody,
    String capture,
    String context) implements Serializable {

    @Serial
    private static final long serialVersionUID = -871237608447215212L;

}
