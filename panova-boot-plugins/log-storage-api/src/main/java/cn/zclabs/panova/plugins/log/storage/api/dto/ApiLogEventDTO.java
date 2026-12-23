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

import cn.zclabs.panova.plugins.log.storage.api.enums.LogApiDirection;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogType;
import lombok.Builder;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 接口日志写事件，可投递缓冲后批量写；公共字段 {@code occurredAt} 取 endedAt，startedAt 单独保存开始时间
 *
 * @param header          日志头
 * @param actionName      接口名称
 * @param permissionCodes 接口权限码列表
 * @param context         执行上下文
 * @param direction       入站或出站
 * @param startedAt       调用开始时间，与公共字段 occurredAt（取 endedAt）分开保存，写入数据库时不能为空
 * @param method          HTTP 方法，写入数据库时不能为空
 * @param path            无查询串的实际 URI 路径
 * @param route           入站取 BEST_MATCHING_PATTERN；缺失为 null，不回退 path；非空时截断到上限；出站为 null
 * @param peer            出站调用的主机名，显式指定正数端口时附加端口；入站为 null
 * @param httpStatus      HTTP 状态码，可空
 * @param bizCode         业务响应码，可空
 * @param result          结果编码，写入数据库时不能为空
 * @param durationMs      耗时，单位毫秒，可空
 * @param requestHeaders  请求头，写入数据库的 JSONB 值不能为空
 * @param queryParams     查询参数，写入数据库的 JSONB 值不能为空
 * @param requestBody     请求正文，可能已截断或脱敏
 * @param responseHeaders 响应头，写入数据库的 JSONB 值不能为空
 * @param responseBody    响应正文，可能已截断或脱敏
 * @param capture         正文采集/截断/跳过元数据，以及 header、query 计数，写入数据库的 JSONB 值不能为空；出站另有 response_read.eof/partial/error
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Builder(toBuilder = true)
public record ApiLogEventDTO(
    LogHeaderDTO header,
    String actionName,
    List<String> permissionCodes,
    LogApiDirection direction,
    Instant startedAt,
    String method,
    String path,
    String route,
    String peer,
    Integer httpStatus,
    String bizCode,
    LogResult result,
    Integer durationMs,
    Map<String, List<String>> requestHeaders,
    Map<String, List<String>> queryParams,
    String requestBody,
    Map<String, List<String>> responseHeaders,
    String responseBody,
    Map<String, Object> capture,
    Map<String, Object> context) implements LogEventDTO {

    /**
     * {@inheritDoc}
     *
     * @return {@link LogType} 接口日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public LogType type() {
        return LogType.API;
    }

    /**
     * 替换日志头并返回新日志事件
     *
     * @param header 更新后的日志头
     * @return {@link ApiLogEventDTO} 新事件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public ApiLogEventDTO withHeader(LogHeaderDTO header) {
        return toBuilder()
            .header(header)
            .build();
    }
}
