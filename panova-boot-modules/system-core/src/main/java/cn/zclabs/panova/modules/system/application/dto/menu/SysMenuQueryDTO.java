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

package cn.zclabs.panova.modules.system.application.dto.menu;

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 菜单分页查询请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "菜单分页查询请求", description = "用于按条件分页查询菜单列表。")
public class SysMenuQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = -8622669490432547641L;

    /**
     * 菜单名称（模糊匹配）
     */
    @Schema(title = "菜单名称", description = "按菜单名称筛选，支持模糊匹配。", example = "用户")
    private String name;

    /**
     * 菜单类型，取值见 {@link MenuType}
     */
    @Schema(title = "菜单类型", description = "菜单类型：0 表示目录(M)，1 表示菜单(C)，2 表示按钮(F)。", example = "1")
    private Integer type;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;
}
