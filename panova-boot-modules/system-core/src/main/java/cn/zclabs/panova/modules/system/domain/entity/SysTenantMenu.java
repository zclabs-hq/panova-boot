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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.entity.HasTenant;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;

/**
 * 租户菜单开通与覆写领域实体
 * <p>
 * 平台为租户开通某菜单，并允许租户仅覆写显示属性（名称、图标、排序和可见性），不改变菜单结构
 * 租户角色绑定菜单前，本表须先有对应记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@SuperBuilder
public class SysTenantMenu extends BaseEntity implements HasTenant {

    @Serial
    private static final long serialVersionUID = -3351753272094741765L;

    /**
     * 租户ID
     */
    private Long tenantId;

    /**
     * 菜单ID，关联 sys_menu.id
     */
    private Long menuId;

    /**
     * 租户级显示名覆写；NULL 表示沿用平台菜单 name
     */
    private String displayName;

    /**
     * 租户级图标覆写；NULL 表示沿用平台菜单 icon
     */
    private String iconOverride;

    /**
     * 租户级排序覆写；NULL 表示沿用平台菜单 sort
     */
    private Integer sortOverride;

    /**
     * 租户级可见性：0-隐藏 1-显示
     */
    private Integer visible;
}
