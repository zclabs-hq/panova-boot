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
 * 在任务列表和详情中展示的源文件名称与大小
 *
 * @param fileId 源文件 ID
 * @param name   原始文件名
 * @param size   文件字节数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "任务源文件", description = "导入或上传任务的源文件名称、大小和文件 ID")
public record TaskSourceFileDTO(
    @Schema(title = "文件 ID") Long fileId,
    @Schema(title = "文件名") String name,
    @Schema(title = "文件大小") long size
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 4729104857362019472L;
}
