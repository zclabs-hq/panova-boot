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
import cn.zclabs.panova.modules.system.api.enums.ImportScope;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Builder;

/**
 * 业务页面查询可用模板
 *
 * @param businessModule 业务模块
 * @param businessType   业务类型
 * @param templateType   模板类型
 * @param purpose        导入范围筛选，列表传 LIST，单据传 RECORD，仅对导入模板有效
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Schema(title = "可用模板筛选", description = "当前工作区对这个业务生效且启用的模板。")
@Builder
public record SysFileTemplateAvailableQueryDTO(
    @NotBlank(message = "{file.template.validation.business.required}") @Size(max = 32)
    @Schema(title = "业务模块", example = "sales") String businessModule,
    @NotBlank(message = "{file.template.validation.business.required}") @Size(max = 64)
    @Schema(title = "业务类型", example = "order") String businessType,
    @NotNull(message = "{file.template.validation.type.required}")
    @Schema(title = "模板类型") FileTemplateType templateType,
    @Schema(title = "导入范围", description = "列表入口传 LIST，单据入口传 RECORD。") ImportScope purpose
) {
}
