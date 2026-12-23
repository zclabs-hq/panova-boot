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

package cn.zclabs.panova.modules.system.api.task.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 后台任务结构化错误明细，对应 {@code result.errors[]}
 *
 * @param row    工作表行号，非行级错误时可为空
 * @param page   页码或分片序号，非分页错误时可为空
 * @param file   出错文件名或单据编号，可为空
 * @param reason 本地化错误原因
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "任务错误明细", description = "后台导入或导出失败时的错误位置和原因")
public record TaskErrorDTO(
    @Schema(title = "行号") Integer row,
    @Schema(title = "页码") Integer page,
    @Schema(title = "文件或单号") String file,
    @Schema(title = "失败原因") String reason
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 2948571920384756192L;
}
