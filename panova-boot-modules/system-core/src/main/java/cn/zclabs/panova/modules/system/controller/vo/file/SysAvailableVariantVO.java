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

package cn.zclabs.panova.modules.system.controller.vo.file;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 同一编码下某一语言版本的可选模板信息与已启用格式列表
 *
 * @param locale      语言编码，例如 zh-CN 或 en-US
 * @param name        按该语言展示的模板名称
 * @param description 按该语言展示的模板说明
 * @param formats     该语言下已启用的格式
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
@Builder
@Schema(title = "可用模板语言版本")
public record SysAvailableVariantVO(
    @Schema(title = "语言版本") String locale,
    @Schema(title = "名称") String name,
    @Schema(title = "说明") String description,
    @Schema(title = "可选格式") List<SysAvailableFormatVO> formats
) {
}
