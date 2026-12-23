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

package cn.zclabs.panova.modules.log.api;

import cn.zclabs.panova.modules.log.api.dto.DataChangeHistoryItemDTO;

import java.time.Instant;
import java.util.List;

/**
 * 单据详情页的变更履历入口，实现放在 log-core
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public interface LogDataChangeHistoryApi {

    /**
     * 按物理表和主键列出时间范围内的变更
     *
     * @param tableName  物理表名
     * @param rowId      主键
     * @param recordedAt 半开时间范围，可空
     * @return {@link List} 履历项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<DataChangeHistoryItemDTO> listByRow(String tableName, Long rowId, List<Instant> recordedAt);
}
