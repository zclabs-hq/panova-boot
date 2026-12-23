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
import jakarta.validation.constraints.Size;

/**
 * 文件模板列表筛选
 *
 * @param businessModule 业务模块，可为空
 * @param businessType   业务类型，可为空
 * @param templateType   模板类型，可为空
 * @param locale         语言版本，可为空
 * @param keyword        按编码、名称、说明或导入用途模糊搜索，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Schema(title = "文件模板筛选", description = "按适用业务、模板类型、语言和关键词筛选，不传时返回全部。")
public record SysFileTemplateQueryDTO(
    @Size(max = 32) @Schema(title = "业务模块", example = "sales") String businessModule,
    @Size(max = 64) @Schema(title = "业务类型", example = "order") String businessType,
    @Schema(title = "模板类型") FileTemplateType templateType,
    @Size(max = 16) @Schema(title = "语言版本", example = "zh-CN") String locale,
    @Size(max = 64) @Schema(title = "搜索关键词") String keyword
) {
}
