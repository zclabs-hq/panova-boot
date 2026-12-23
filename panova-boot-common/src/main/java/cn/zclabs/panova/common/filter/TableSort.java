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

package cn.zclabs.panova.common.filter;

import cn.zclabs.panova.common.enums.ContractEnum;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/**
 * 服务端表格的一条排序
 * <p>
 * 网络协议与保存视图统一使用字段标识加显式方向，未提供方向时由请求校验直接拒绝，不做静默默认
 *
 * @param fieldKey  服务端字段目录中的字段标识
 * @param direction 排序方向
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Schema(title = "服务端表格排序", description = "用于指定服务端表格排序的字段和方向。")
public record TableSort(
    @NotBlank(message = "{common.validation.sort.field.required}")
    @Size(max = 64, message = "{common.validation.sort.field.max-length}")
    @Schema(title = "字段标识", description = "用于区分表格字段的稳定标识。", example = "createdAt") String fieldKey,
    @NotNull(message = "{common.validation.sort.direction.required}")
    @Schema(title = "排序方向", description = "字段的排序方向，可选升序或降序。", example = "DESC") Direction direction
) implements Serializable {

    @Serial
    private static final long serialVersionUID = -3459133427803548274L;

    /**
     * 排序方向
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    @ContractEnum(dict = true)
    public enum Direction {
        /**
         * 升序
         */
        ASC,

        /**
         * 降序
         */
        DESC
    }
}
