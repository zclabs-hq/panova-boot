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
 * 后台任务结果中的成品或分包文件描述，对应 {@code result.files[]}
 *
 * @param fileId 归档文件 ID
 * @param name   可读文件名，含扩展名
 * @param size   文件字节数
 * @param range  分包区间说明，如行号或单号范围，单包时可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "任务成品文件", description = "多文件或分包导出任务中的一个结果文件")
public record TaskResultFileDTO(
    @Schema(title = "文件 ID") Long fileId,
    @Schema(title = "文件名") String name,
    @Schema(title = "文件大小") long size,
    @Schema(title = "范围说明") String range
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = -6748392019485726384L;
}
