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

package cn.zclabs.panova.modules.system.application.dto.tenant.menu;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.util.List;

/**
 * 根据已预览的套餐版本与目标菜单集合重置菜单
 *
 * @param planId          预览时的套餐 ID
 * @param expectedMenuIds 预览返回的完整目标菜单 ID 列表
 * @param tenantVersion   预览时的租户版本
 * @param planVersion     预览时的套餐版本
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Schema(title = "按套餐重置菜单", description = "提交菜单重置预览中的套餐、目标菜单集合和版本号，任一内容已变更时需重新预览")
public record SysTenantPlanMenuResetDTO(
    @Schema(title = "套餐 ID", description = "菜单重置预览返回的套餐 ID")
    @NotNull(message = "{common.validation.value.required}") Long planId,
    @Schema(title = "预期菜单集合", description = "菜单重置预览返回的完整目标菜单 ID 列表")
    @NotNull(message = "{system.tenant-menu.validation.menus.required}")
    List<@NotNull(message = "{system.tenant-menu.validation.menus.required}") Long> expectedMenuIds,
    @Schema(title = "租户版本", description = "菜单重置预览返回的租户版本号")
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}") Integer tenantVersion,
    @Schema(title = "套餐版本", description = "菜单重置预览返回的套餐版本号")
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}") Integer planVersion) {
}
