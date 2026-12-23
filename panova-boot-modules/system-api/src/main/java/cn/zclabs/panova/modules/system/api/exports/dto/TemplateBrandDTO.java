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

package cn.zclabs.panova.modules.system.api.exports.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

/**
 * 本次导出采用的公司名称、Logo 和页脚文字，省略的字段沿用工作区的消息设置
 *
 * @param logoFileId  Logo 文件 ID，按当前用户的文件权限读取
 * @param companyName 公司名称，传空字符串可清空
 * @param footer      页脚文字，传空字符串可清空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-12
 */
@Builder(toBuilder = true)
@Schema(title = "导出品牌", description = "逐字段覆盖工作区的公司名称、Logo 和页脚。")
public record TemplateBrandDTO(
    @Schema(title = "Logo 文件 ID") Long logoFileId,
    @Schema(title = "公司名称") String companyName,
    @Schema(title = "页脚文字") String footer
) {
}
