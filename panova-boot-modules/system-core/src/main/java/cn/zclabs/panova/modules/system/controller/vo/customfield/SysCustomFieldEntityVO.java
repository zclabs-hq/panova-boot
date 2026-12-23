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

package cn.zclabs.panova.modules.system.controller.vo.customfield;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * 支持自定义字段的已注册业务实体选项
 *
 * @param entityCode              业务实体编码
 * @param label                   按当前语言翻译后的实体名称
 * @param supportsFieldPermission 是否已接入字段级权限资源，决定前端是否展示字段权限开关
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Schema(title = "自定义字段实体选项", description = "已注册支持自定义字段的业务实体编码与展示名称。")
public record SysCustomFieldEntityVO(
    @Schema(title = "业务实体编码", description = "业务实体唯一编码。", example = "sales.order") String entityCode,
    @Schema(title = "实体名称", description = "按当前语言翻译后的实体展示名称。", example = "销售订单") String label,
    @Schema(title = "支持字段权限", description = "对应实体是否已登记字段权限资源。", example = "true") boolean supportsFieldPermission
) {
}
