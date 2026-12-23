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

package cn.zclabs.panova.modules.log.application.service;

import cn.zclabs.panova.modules.log.api.LogDataChangeHistoryApi;
import cn.zclabs.panova.modules.log.api.dto.DataChangeHistoryItemDTO;
import cn.zclabs.panova.modules.log.application.assembler.LogDataChangeAssembler;
import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import cn.zclabs.panova.modules.log.application.guard.LogFieldChangeSanitizer;
import cn.zclabs.panova.modules.log.application.guard.LogQueryGuard;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.policy.LogQueryRangePolicy;
import cn.zclabs.panova.modules.log.domain.repository.LogDataChangeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * 单据详情页读数据变更履历，时间范围都空时默认最近 90 天
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
@Service
@RequiredArgsConstructor
public class LogDataChangeHistoryApiService implements LogDataChangeHistoryApi {

    private final LogDataChangeRepository logDataChangeRepository;

    private final LogQueryGuard logQueryGuard;

    private final LogDataChangeAssembler logDataChangeAssembler;

    private final LogFieldChangeSanitizer logFieldChangeSanitizer;

    /**
     * 按物理表和主键列出时间范围内的变更，并剔除当前查看人隐藏的字段及前后值
     *
     * @param tableName  物理表名
     * @param rowId      主键
     * @param recordedAt 半开时间范围，可空
     * @return {@link List} 履历项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @Override
    public List<DataChangeHistoryItemDTO> listByRow(String tableName, Long rowId, List<Instant> recordedAt) {
        List<LogDataChange> changes = logDataChangeRepository.findDataChangeByRow(tableName, rowId,
            LogQueryDTO.rangeOrDefault(recordedAt, LogQueryRangePolicy.HISTORY_DEFAULT_LOOKBACK_DAYS),
            logQueryGuard.currentScope());
        LogFieldChangeSanitizer.SanitizeRule rule = logFieldChangeSanitizer.sanitizeRule(tableName);
        return changes.stream()
            .map(logDataChangeAssembler::toHistoryItem)
            .map(item -> logFieldChangeSanitizer.sanitizeHistoryItem(item, rule))
            .toList();
    }
}
