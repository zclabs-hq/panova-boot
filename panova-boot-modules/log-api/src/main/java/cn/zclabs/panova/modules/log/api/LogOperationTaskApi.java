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

import cn.zclabs.panova.modules.log.api.dto.OperationTaskAccessDTO;

import java.util.Optional;
import java.util.UUID;

/**
 * 任务模块通过此接口检查当前用户能否从操作日志查看关联任务
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public interface LogOperationTaskApi {

    /**
     * 在当前用户的数据范围内查找操作日志，返回关联的任务 ID 和访问权限
     *
     * @param operationId 操作日志主键
     * @return {@link Optional} 找不到日志或无法解析任务 ID 时为空，有结果时仍需检查 {@code accessible}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    Optional<OperationTaskAccessDTO> getTaskAccess(UUID operationId);
}
