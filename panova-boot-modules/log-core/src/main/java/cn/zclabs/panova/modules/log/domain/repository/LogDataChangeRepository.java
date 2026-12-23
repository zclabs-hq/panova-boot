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

package cn.zclabs.panova.modules.log.domain.repository;

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.modules.log.application.dto.datachange.LogDataChangeQueryDTO;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChange;
import cn.zclabs.panova.modules.log.domain.entity.LogDataChangeTableCount;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 数据变更日志仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public interface LogDataChangeRepository {

    /**
     * 分页查数据变更
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 数据变更页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    RPage<LogDataChange> findPageDataChange(LogDataChangeQueryDTO query, LogQueryScope scope);

    /**
     * 按主键查数据变更
     *
     * @param id    主键
     * @param scope 可见范围
     * @return {@link Optional} 数据变更
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    Optional<LogDataChange> findDataChange(UUID id, LogQueryScope scope);

    /**
     * 按物理表和主键列出时间范围内的变更
     *
     * @param tableName  物理表名
     * @param rowId      主键
     * @param recordedAt 半开时间范围
     * @param scope      可见范围
     * @return {@link List} 变更列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<LogDataChange> findDataChangeByRow(String tableName, Long rowId, List<Instant> recordedAt, LogQueryScope scope);


    /**
     * 读取这些追踪标识下指定行的数据变更，按记录时间正序
     *
     * @param traceIds   追踪标识，不能为空
     * @param rowId      主键文本，单据 ID 全局唯一，不需要再限定表
     * @param recordedAt 半开时间范围
     * @param scope      可见范围
     * @return {@link List} 变更列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<LogDataChange> findDataChangeByTraces(List<String> traceIds, String rowId, List<Instant> recordedAt,
                                               LogQueryScope scope);

    /**
     * 按追踪标识和表统计指定行以外的变更行数，不读取变更取值
     *
     * @param traceIds   追踪标识，不能为空
     * @param rowId      需要排除的行主键文本
     * @param recordedAt 半开时间范围
     * @param scope      可见范围
     * @return {@link List} 每个追踪标识下各表的行数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    List<LogDataChangeTableCount> countOtherRowsByTraces(List<String> traceIds, String rowId, List<Instant> recordedAt,
                                                         LogQueryScope scope);

}
