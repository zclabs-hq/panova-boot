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

import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * 日志查询共用条件，可选值为空时忽略；本对象及 tenantFilter 不能为 null
 *
 * @param recordedAt   recorded_at 半开区间 [开始, 结束)；空或缺项则不加对应边界
 * @param traceId      追踪标识，精确匹配；空则忽略
 * @param tenantFilter 服务端确认的租户筛选与工作区身份
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Builder
public record LogQueryFilterDTO(
    List<Instant> recordedAt,
    String traceId,
    LogTenantFilterDTO tenantFilter) {
}
