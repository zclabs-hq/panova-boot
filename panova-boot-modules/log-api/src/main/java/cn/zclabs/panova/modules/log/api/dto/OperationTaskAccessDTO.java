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

package cn.zclabs.panova.modules.log.api.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

/**
 * 从操作日志查看关联任务的权限校验结果
 *
 * @param operationId 操作日志主键
 * @param taskId      日志附加数据关联的后台任务 ID
 * @param bizId       关联单据 ID，可为空
 * @param bizNo       关联单据编号，可为空
 * @param tenantId    日志所属租户 ID，平台日志为空
 * @param accessible  当前用户是否有权读取该操作日志条目
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "操作日志任务访问信息", description = "供任务模块判断当前用户能否通过操作日志查看关联任务")
public record OperationTaskAccessDTO(
    @Schema(title = "操作日志主键") UUID operationId,
    @Schema(title = "关联任务 ID") Long taskId,
    @Schema(title = "关联单据 ID") Long bizId,
    @Schema(title = "关联单据编号") String bizNo,
    @Schema(title = "所属租户 ID") Long tenantId,
    @Schema(title = "是否允许读取") boolean accessible
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -7382910485736291048L;
}
