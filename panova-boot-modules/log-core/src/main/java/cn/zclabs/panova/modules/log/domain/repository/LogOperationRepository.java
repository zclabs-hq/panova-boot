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
import cn.zclabs.panova.modules.log.application.dto.history.LogOperationHistoryQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.operation.LogOperationQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.operation.LogOperationVO;
import cn.zclabs.panova.modules.log.domain.entity.LogOperation;
import cn.zclabs.panova.modules.log.domain.entity.LogOperationTimelineEntry;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 操作日志仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
public interface LogOperationRepository {

    /**
     * 分页查操作日志
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 操作日志页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    RPage<LogOperation> findPageOperation(LogOperationQueryDTO query, LogQueryScope scope);

    /**
     * 按主键查操作日志
     *
     * @param id    主键
     * @param scope 可见范围
     * @return {@link Optional} 操作日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    Optional<LogOperation> findOperation(UUID id, LogQueryScope scope);

    /**
     * 读取日志列表展示数据
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 日志列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    RPage<LogOperationVO> findPageOperationVO(LogOperationQueryDTO query, LogQueryScope scope);

    /**
     * 读取日志详情展示数据
     *
     * @param id    主键
     * @param scope 可见范围
     * @return {@link Optional} 日志详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    Optional<LogOperationDetailVO> findOperationDetailVO(UUID id, LogQueryScope scope);


    /**
     * 分页读取单据时间线，合并操作日志和主表行未经系统的直接修改
     *
     * @param query      单据操作记录查询
     * @param recordedAt 已补齐的半开时间范围
     * @param scope      可见范围
     * @return {@link RPage} 时间线，按记录时间倒序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    RPage<LogOperationTimelineEntry> findPageBizTimeline(LogOperationHistoryQueryDTO query, List<Instant> recordedAt,
                                                         LogQueryScope scope);

}
