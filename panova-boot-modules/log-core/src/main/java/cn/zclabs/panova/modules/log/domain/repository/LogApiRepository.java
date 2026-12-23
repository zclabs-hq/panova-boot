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
import cn.zclabs.panova.modules.log.application.dto.api.LogApiQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.api.LogApiVO;
import cn.zclabs.panova.modules.log.domain.entity.LogApi;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * 接口日志仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
public interface LogApiRepository {

    /**
     * 分页查接口日志
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 接口日志页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    RPage<LogApi> findPageApi(LogApiQueryDTO query, LogQueryScope scope);

    /**
     * 按主键查接口日志
     *
     * @param id    主键
     * @param scope 可见范围
     * @return {@link Optional} 接口日志
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    Optional<LogApi> findApi(UUID id, LogQueryScope scope);

    /**
     * 在给定记录时间范围内按主键查接口日志，范围限定扫描的分区
     *
     * @param id         主键
     * @param recordedAt 记录时间半开区间 [开始, 结束)
     * @param scope      可见范围
     * @return {@link Optional} 接口日志；范围内没有或已过保留期时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    Optional<LogApi> findApi(UUID id, List<Instant> recordedAt, LogQueryScope scope);

    /**
     * 读取日志列表展示数据
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 日志列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    RPage<LogApiVO> findPageApiVO(LogApiQueryDTO query, LogQueryScope scope);

    /**
     * 读取日志详情展示数据
     *
     * @param id    主键
     * @param scope 可见范围
     * @return {@link Optional} 日志详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    Optional<LogApiDetailVO> findApiDetailVO(UUID id, LogQueryScope scope);

}
