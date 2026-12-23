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

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 单行履历存储查询；{@code tenantFilter} 对象不能为 null；表名、行主键与时间窗为空则忽略对应条件
 *
 * @param tableName    物理表名，精确匹配；空则忽略
 * @param rowId        主键文本，精确匹配；空则忽略
 * @param recordedAt   recorded_at 半开区间 [开始, 结束)；空或缺项则不加对应边界
 * @param limit        条数上限，必须大于 0
 * @param tenantFilter 服务端确认的租户筛选与工作区身份
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public record LogDataChangeRowStorageQueryDTO(
    String tableName,
    String rowId,
    List<Instant> recordedAt,
    LogTenantFilterDTO tenantFilter,
    int limit) implements Serializable {

    /**
     * 拒绝非正数上限，避免 {@code LIMIT} 拼进无效条数
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    public LogDataChangeRowStorageQueryDTO {
        if (limit <= 0) {
            throw new IllegalArgumentException("单行履历条数上限必须大于 0");
        }
    }

    @Serial
    private static final long serialVersionUID = 3980529315574872600L;

}
