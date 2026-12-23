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

package cn.zclabs.panova.modules.system.api.imports.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 导入校验或写入失败的结构化错误明细
 *
 * @param row    工作表行号，从 1 开始，非行级错误时可为空
 * @param page   页码或分片编号，非分页错误时可为空
 * @param file   出错文件名或单据号，可为空
 * @param reason 本地化后的失败原因说明
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "导入错误明细", description = "导入校验或写入失败时的错误位置和原因")
public record ImportErrorDTO(
    @Schema(title = "行号") Integer row,
    @Schema(title = "页码") Integer page,
    @Schema(title = "文件或单号") String file,
    @Schema(title = "失败原因") String reason
) implements Serializable {

    /**
     * 序列化版本
     */
    @Serial
    private static final long serialVersionUID = 5829104736192047183L;
}
