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

import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 菜单数据对象，映射 sys_menu 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_menu", excludeProperty = {"tenantId"})
public class SysMenuDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -2415159073594677305L;

    /**
     * 父节点 ID，顶级菜单为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    private Long parentId;

    /**
     * 菜单名称
     */
    private String name;

    /**
     * 菜单类型，取值见 {@link MenuType}
     */
    private Integer type;

    /**
     * 多语言 Key，目录/菜单/按钮有效
     */
    private String i18nKey;

    /**
     * 路由名称，前端唯一标识，目录/菜单有效
     */
    private String routeName;

    /**
     * 路由路径，目录/菜单有效
     */
    private String routePath;

    /**
     * 前端组件路径，菜单有效
     */
    private String component;

    /**
     * 图标标识，目录/菜单有效
     */
    private String icon;

    /**
     * 是否可见：0-隐藏 1-显示，目录/菜单有效
     */
    private Integer visible;

    /**
     * 路由缓存：0-否 1-是，菜单有效
     */
    private Integer keepAlive;

    /**
     * 外链地址，在新标签页打开，菜单有效
     */
    private String linkUrl;

    /**
     * 内嵌 iframe 链接，菜单有效
     */
    private String iframeUrl;

    /**
     * 权限标识，冒号三段式如 sys:user:add，按钮有效
     */
    private String permission;

    /**
     * 顶层菜单分组 Label，仅顶层目录/菜单生效
     */
    private String groupLabel;

    /**
     * JSON 菜单可用域，1 为平台、2 为租户、空数组表示均不可见，由 Assembler 转换
     */
    private String menuDomains;

    /**
     * 排序值，值越小越靠前
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 所属前端插件标识（对应前端 PanovaPlugin.id），为空表示宿主核心菜单，编辑清空时写回 NULL
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String pluginId;
}
