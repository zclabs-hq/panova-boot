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
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionGroupQueryDTO;
import cn.zclabs.panova.modules.log.application.dto.exception.LogExceptionQueryDTO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionDetailVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionGroupVO;
import cn.zclabs.panova.modules.log.controller.vo.exception.LogExceptionVO;
import cn.zclabs.panova.modules.log.domain.model.LogQueryScope;

import java.util.Optional;
import java.util.UUID;

/**
 * 异常日志仓储
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
public interface LogExceptionRepository {

    /**
     * 读取日志列表展示数据
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 日志列表页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    RPage<LogExceptionVO> findPageExceptionVO(LogExceptionQueryDTO query, LogQueryScope scope);

    /**
     * 读取日志详情展示数据
     *
     * @param id    主键
     * @param scope 可见范围
     * @return {@link Optional} 日志详情
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    Optional<LogExceptionDetailVO> findExceptionDetailVO(UUID id, LogQueryScope scope);

    /**
     * 读取异常聚合展示数据
     *
     * @param query 查询条件
     * @param scope 可见范围
     * @return {@link RPage} 异常聚合页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    RPage<LogExceptionGroupVO> findPageExceptionGroupVO(LogExceptionGroupQueryDTO query, LogQueryScope scope);
}
