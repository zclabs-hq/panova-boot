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
 * 接口日志存储记录，供 log-core 转领域对象；JSON 文本保持存储形态
 *
 * @param actionName      接口名称
 * @param permissionCodes 接口权限码列表
 * @param context         执行上下文
 * @param id              记录主键，由 Java 采集端生成的 UUID，不为空
 * @param occurredAt      接口日志取 endedAt，UTC Instant，不为空；不是 startedAt
 * @param recordedAt      组装日志公共信息时的 Instant.now()，也是分区键；不是 JDBC 提交时刻
 * @param traceId         请求或任务追踪标识，可空
 * @param tenantId        归属租户；空表示平台后台或尚未绑定租户
 * @param actorId         真实操作人；无登录上下文时可空
 * @param actorName       操作人姓名或账号，可空
 * @param source          来源编码，对应 LogSource 落库文本
 * @param clientIp        来源 IP，库列 INET 可空；取不到 IP 时为 null，其余按 INET 类型绑定，非法值会失败
 * @param clientRegion    IP 归属地，库列可空，不保证空串
 * @param direction       入站或出站，对应 LogApiDirection 编码
 * @param startedAt       调用开始时间，与 occurredAt（endedAt）分开保存，不为空
 * @param method          HTTP 方法，不为空
 * @param path            无查询串的实际 URI 路径
 * @param route           入站取 BEST_MATCHING_PATTERN；缺失为 null，不回退 path；非空时截断到上限；出站为 null
 * @param peer            出站调用的主机名，显式指定正数端口时附加端口；入站为 null
 * @param httpStatus      HTTP 状态码，可空
 * @param bizCode         业务响应码，可空
 * @param result          结果编码，对应 LogResult 落库文本，不为空
 * @param durationMs      耗时，单位毫秒，可空
 * @param requestHeaders  请求头 JSON 文本，不为空
 * @param queryParams     查询参数 JSON 文本，不为空
 * @param requestBody     请求正文，可能已截断或脱敏，可空
 * @param responseHeaders 响应头 JSON 文本，不为空
 * @param responseBody    响应正文，可能已截断或脱敏，可空
 * @param capture         正文采集/截断/跳过元数据与 header、query 计数的 JSON，不为空；出站另有 response_read.eof/partial/error
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
public record LogApiDTO(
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
    String context) {
}
