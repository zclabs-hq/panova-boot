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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户菜单显示属性覆写请求：不改菜单结构，对已开通菜单的显示名、图标、排序和可见性做租户级覆写
 * 字段为 NULL 表示沿用平台原值，{@code visible} 不允许传 NULL
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户菜单显示属性覆写请求", description = "用于调整租户菜单的显示名称、图标、顺序和可见性。")
public class SysTenantMenuOverrideDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -8530287595431408428L;

    /**
     * 租户菜单开通关系 ID
     */
    @NotNull(message = "{common.validation.value.required}")
    @Schema(title = "租户菜单关系 ID", description = "打开编辑界面时读取到的租户菜单关系唯一编号。")
    private Long id;

    /**
     * 已开通菜单 ID
     */
    @NotNull(message = "{system.tenant-menu.validation.menu.required}")
    @Schema(title = "已开通菜单 ID", description = "用于标识已开通菜单的唯一编号。", example = "1888888888888888888")
    private Long menuId;

    /**
     * 租户级显示名覆写；NULL 表示清除覆写沿用平台菜单 name
     */
    @Size(max = 64, message = "{system.tenant-menu.validation.display-name.max-length}")
    @Schema(title = "租户级显示名", description = "用于展示和识别租户级显示名；空表示清除覆写沿用平台菜单的名称。", example = "我的工单")
    private String displayName;

    /**
     * 租户级图标覆写；NULL 表示清除覆写沿用平台菜单 icon
     */
    @Size(max = 64, message = "{system.tenant-menu.validation.icon.max-length}")
    @Schema(title = "租户级图标", description = "租户自定义的菜单图标；传空值时清除覆写并沿用平台菜单图标。", example = "ep:tickets")
    private String iconOverride;

    /**
     * 租户级排序覆写；NULL 表示清除覆写沿用平台菜单 sort
     */
    @Schema(title = "租户级排序", description = "租户自定义的菜单顺序；传空值时清除覆写并沿用平台菜单顺序。", example = "10")
    private Integer sortOverride;

    /**
     * 租户级可见性：0-隐藏 1-显示
     */
    @NotNull(message = "{system.tenant-menu.validation.visible.required}")
    @Min(value = 0, message = "{system.tenant-menu.validation.visible.range}")
    @Max(value = 1, message = "{system.tenant-menu.validation.visible.range}")
    @Schema(title = "租户级可见性", description = "租户级可见性：0 表示隐藏，1 表示显示。", example = "1")
    private Integer visible;

    /**
     * 租户菜单开通关系乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "打开编辑界面时读取到的租户菜单关系版本号。")
    private Integer version;
}
