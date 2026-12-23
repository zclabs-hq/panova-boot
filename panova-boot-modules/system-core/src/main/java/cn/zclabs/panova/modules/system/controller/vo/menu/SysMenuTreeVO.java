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

package cn.zclabs.panova.modules.system.controller.vo.menu;

import cn.zclabs.panova.modules.system.controller.vo.tenant.menu.SysTenantMenuVO;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.ArrayList;
import java.util.List;

/**
 * 菜单管理树节点响应对象（含子节点，用于管理端左右布局右侧子树）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@SuperBuilder
@Schema(title = "菜单树节点", description = "构建菜单树所需的节点信息。")
public class SysMenuTreeVO extends SysMenuVO {

    @Serial
    private static final long serialVersionUID = 3812764019847261053L;

    /**
     * 租户菜单显示配置；平台工作区不返回；租户工作区的目录和菜单返回，按钮不支持显示覆写
     */
    @JsonInclude(JsonInclude.Include.NON_NULL)
    @Schema(title = "租户菜单显示配置", description = "仅租户菜单管理树返回的平台原值与租户覆写值。")
    private SysTenantMenuVO tenantMenu;

    /**
     * 子节点列表
     */
    @Schema(title = "子节点列表", description = "当前节点直接包含的下级节点列表。")
    @Builder.Default
    private List<SysMenuTreeVO> children = new ArrayList<>();
}
