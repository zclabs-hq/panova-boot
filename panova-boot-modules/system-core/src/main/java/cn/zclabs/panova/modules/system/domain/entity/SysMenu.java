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
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;

/**
 * 菜单领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysMenu extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 5157268542989856347L;

    /**
     * 父节点 ID，顶级菜单为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    private Long parentId;

    /**
     * 菜单名称
     */
    private String name;

    /**
     * 顶层菜单分组 Label，仅顶层目录/菜单生效
     */
    private String groupLabel;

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
     * 排序值
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;

    /**
     * 菜单可用域集合：1-平台 / 2-租户，可多选；空集合表示任何域都不展示
     */
    private List<Integer> domains;

    /**
     * 所属前端插件标识（对应前端 PanovaPlugin.id），为空表示宿主核心菜单
     */
    private String pluginId;

    /**
     * 判断是否为目录，目录下只能挂目录或菜单
     *
     * @return {@code boolean} true 表示目录类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isDirectory() {
        return MenuType.DIRECTORY.matches(this.type);
    }

    /**
     * 判断是否为菜单，菜单下只能挂按钮
     *
     * @return {@code boolean} true 表示菜单类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isMenu() {
        return MenuType.MENU.matches(this.type);
    }

    /**
     * 判断是否为按钮，按钮下不能再挂子节点
     *
     * @return {@code boolean} true 表示按钮类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isButton() {
        return MenuType.BUTTON.matches(this.type);
    }
}
