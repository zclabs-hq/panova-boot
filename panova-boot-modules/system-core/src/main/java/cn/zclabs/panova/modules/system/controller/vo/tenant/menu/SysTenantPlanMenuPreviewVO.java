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

package cn.zclabs.panova.modules.system.controller.vo.tenant.menu;

import io.swagger.v3.oas.annotations.media.Schema;

import java.util.List;

/**
 * 套餐菜单重置差异
 *
 * @param planId        套餐 ID
 * @param planName      套餐名称
 * @param tenantVersion 租户版本
 * @param planVersion   套餐版本
 * @param menuIds       应用后的菜单
 * @param addedIds      将开通的菜单
 * @param removedIds    将关闭的菜单
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Schema(title = "套餐菜单重置预览", description = "按当前套餐重置菜单的差异及确认重置所需的版本号")
public record SysTenantPlanMenuPreviewVO(
    @Schema(title = "套餐 ID", description = "本次菜单重置所依据的当前套餐 ID") Long planId,
    @Schema(title = "套餐名称", description = "本次菜单重置所依据的当前套餐名称") String planName,
    @Schema(title = "租户版本", description = "预览时的租户版本号，确认重置时原样提交") Integer tenantVersion,
    @Schema(title = "套餐版本", description = "预览时的套餐版本号，确认重置时原样提交") Integer planVersion,
    @Schema(title = "重置后菜单", description = "按当前套餐计算并补齐父级后的完整菜单 ID 列表") List<Long> menuIds,
    @Schema(title = "待开通菜单", description = "重置后将新增开通的菜单 ID 列表") List<Long> addedIds,
    @Schema(title = "待关闭菜单", description = "重置后将移除的已开通菜单 ID 列表") List<Long> removedIds) {
}
