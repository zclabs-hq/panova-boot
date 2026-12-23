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

import jakarta.validation.constraints.*;

import java.util.List;

/**
 * 批量读取单据文件缩略图请求；不属于该单据的文件不返回缩略图
 *
 * @param businessModule 业务模块，例如 sales
 * @param businessType   模块内的业务类型，例如 order
 * @param businessId     业务记录 ID，不是文件 ID
 * @param ids            需要缩略图的文件 ID，单次最多 {@value #MAX_BATCH_SIZE} 个
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public record SysFileThumbnailDTO(
    @NotBlank @Size(max = 32) String businessModule,
    @NotBlank @Size(max = 64) String businessType,
    @NotNull @Positive Long businessId,
    @NotEmpty @Size(max = MAX_BATCH_SIZE) List<@NotNull @Positive Long> ids
) {

    /**
     * 单次请求的文件数上限，缩略图逐个生成，批次过大会拖长单次请求
     */
    public static final int MAX_BATCH_SIZE = 20;

    /**
     * 文件所属单据
     *
     * @return {@link SysFileOwnerDTO} 所属单据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-15
     */
    public SysFileOwnerDTO owner() {
        return SysFileOwnerDTO.builder().businessModule(businessModule).businessType(businessType)
            .businessId(businessId).build();
    }
}
