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

import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 按追踪标识批量读取一批操作对应的数据变更；{@code tenantFilter} 对象不能为 null
 *
 * @param traceIds     追踪标识，不能为空
 * @param rowId        单据主键文本，不能为空；单据 ID 全局唯一，不需要再限定表
 * @param recordedAt   recorded_at 半开区间 [开始, 结束)，用来裁剪分区
 * @param tenantFilter 服务端确认的租户筛选与工作区身份
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogDataChangeTraceStorageQueryDTO(
    List<String> traceIds,
    String rowId,
    List<Instant> recordedAt,
    LogTenantFilterDTO tenantFilter) implements Serializable {

    @Serial
    private static final long serialVersionUID = -1937386388651263184L;

    /**
     * 拒绝空的追踪标识和行主键，避免拼出 {@code IN ()} 或丢掉行条件后读到其他行的取值
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public LogDataChangeTraceStorageQueryDTO {
        if (ObjectUtils.isEmpty(traceIds)) {
            throw new IllegalArgumentException("按追踪标识查询数据变更时追踪标识不能为空");
        }
        if (StringUtils.isBlank(rowId)) {
            throw new IllegalArgumentException("按追踪标识查询数据变更时行主键不能为空");
        }
        traceIds = List.copyOf(traceIds);
    }
}
