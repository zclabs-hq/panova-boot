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

import cn.zclabs.panova.modules.system.api.enums.FileTemplateType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 按编码定位一组模板记录，用于租户整组覆盖和恢复继承
 *
 * @param businessModule 业务模块
 * @param businessType   业务类型
 * @param templateType   模板类型
 * @param code           模板编码
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Schema(title = "模板编码组", description = "业务、模板类型和编码。")
public record SysFileTemplateGroupDTO(
    @NotBlank(message = "{file.template.validation.business.required}") @Size(max = 32)
    @Schema(title = "业务模块", example = "sales") String businessModule,
    @NotBlank(message = "{file.template.validation.business.required}") @Size(max = 64)
    @Schema(title = "业务类型", example = "order") String businessType,
    @NotNull(message = "{file.template.validation.type.required}")
    @Schema(title = "模板类型") FileTemplateType templateType,
    @NotBlank(message = "{file.template.validation.code.required}") @Size(max = 64)
    @Schema(title = "模板编码", example = "invoice") String code
) {
}
