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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户菜单开通与覆写数据对象，映射 sys_tenant_menu 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_tenant_menu")
public class SysTenantMenuDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -7138291046583902417L;

    /**
     * 菜单ID，关联 sys_menu.id；必须是可用域含租户的可分配菜单
     */
    private Long menuId;

    /**
     * 租户级显示名覆写，NULL 表示沿用平台菜单 name
     * 覆写字段更新策略为 ALWAYS：置空需真正写入 NULL 才能恢复平台默认，不能被 NOT_NULL 策略跳过
     */
    @TableField(value = "display_name", updateStrategy = FieldStrategy.ALWAYS)
    private String displayName;

    /**
     * 租户级图标覆写，NULL 表示沿用平台菜单 icon
     */
    @TableField(value = "icon_override", updateStrategy = FieldStrategy.ALWAYS)
    private String iconOverride;

    /**
     * 租户级排序覆写，NULL 表示沿用平台菜单 sort
     */
    @TableField(value = "sort_override", updateStrategy = FieldStrategy.ALWAYS)
    private Integer sortOverride;

    /**
     * 租户级可见性：0-隐藏 1-显示
     */
    private Integer visible;
}
