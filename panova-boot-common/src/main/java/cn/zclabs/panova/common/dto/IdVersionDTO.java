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

package cn.zclabs.panova.common.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

/**
 * 携带主键和版本号的通用请求项，用于单条删除或批量版本校验
 *
 * @param id      记录主键 ID
 * @param version 记录当前的乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(description = "对象主键与乐观锁版本")
public record IdVersionDTO(
    @Schema(description = "主键 ID", example = "1")
    @NotNull(message = "{common.validation.value.required}")
    Long id,
    @Schema(description = "乐观锁版本号", example = "0")
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    Integer version
) {
}
