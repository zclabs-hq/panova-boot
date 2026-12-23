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

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户菜单开通关系分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户菜单开通关系分页查询请求", description = "用于按条件分页查询租户菜单开通关系列表。")
public class SysTenantMenuQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -7151533932891677152L;

    /**
     * 租户ID
     */
    @Schema(title = "租户 ID", description = "平台后台查询指定租户的菜单开通情况时使用的租户标识。", example = "1888888888888888888")
    private Long tenantId;

    /**
     * 菜单ID
     */
    @Schema(title = "菜单 ID", description = "按菜单ID进行精确筛选，某菜单已开通哪些租户。", example = "1888888888888888888")
    private Long menuId;

    /**
     * 可见性：0-隐藏 1-显示
     */
    @Schema(title = "可见性过滤", description = "可见性过滤：0 表示隐藏，1 表示显示。", example = "1")
    private Integer visible;
}
