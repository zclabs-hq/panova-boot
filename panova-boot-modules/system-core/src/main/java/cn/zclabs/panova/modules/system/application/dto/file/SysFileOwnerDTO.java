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

package cn.zclabs.panova.modules.system.application.dto.file;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Builder;

/**
 * 文件所属单据；带单据访问文件时，权限交给单据所属模块判断，并核对文件确实关联到该单据
 *
 * @param businessModule 业务模块，例如 sales
 * @param businessType   模块内的业务类型，例如 order
 * @param businessId     业务记录 ID，不是文件 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Builder
public record SysFileOwnerDTO(
    @NotBlank @Size(max = 32) String businessModule,
    @NotBlank @Size(max = 64) String businessType,
    @NotNull @Positive Long businessId
) {
}
