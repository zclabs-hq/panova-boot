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

package cn.zclabs.panova.modules.system.controller.vo.auth;

import cn.zclabs.panova.modules.system.api.enums.MenuType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.*;

import java.io.Serial;
import java.io.Serializable;
import java.util.ArrayList;
import java.util.List;

/**
 * 认证场景菜单树节点，只保留侧边栏路由所需字段，不返回创建时间、更新时间和版本号等管理字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "认证菜单树节点", description = "接口返回的认证菜单树节点（会话场景）。")
public class SysAuthMenuTreeVO implements Serializable {

    @Serial
    private static final long serialVersionUID = -7264918304756102938L;

    /**
     * 菜单 ID
     */
    @Schema(title = "菜单 ID", description = "用于标识菜单的唯一编号。", example = "1925334124419710977")
    private Long id;

    /**
     * 父节点 ID
     */
    @Schema(title = "父节点 ID", description = "当前节点的直接上级节点标识。", example = "0")
    private Long parentId;

    /**
     * 菜单名称
     */
    @Schema(title = "菜单名称", description = "用于展示和识别菜单的名称。", example = "系统管理")
    private String name;

    /**
     * 所属前端插件标识（对应前端 PanovaPlugin.id），为空表示宿主核心菜单
     */
    @Schema(title = "所属前端插件标识", description = "对应前端 PanovaPlugin.id；为空表示宿主核心菜单。", example = "workflow")
    private String pluginId;

    /**
     * 顶层菜单分组 Label，仅顶层目录/菜单生效
     */
    @Schema(title = "顶层菜单分组 Label", description = "顶层目录或菜单在导航栏中显示的分组标签。", example = "nav.menu")
    private String groupLabel;

    /**
     * 菜单类型，取值见 {@link MenuType}
     */
    @Schema(title = "菜单类型", description = "菜单类型：0 表示目录(M)，1 表示菜单(C)，2 表示按钮(F)。", example = "0")
    private Integer type;

    /**
     * 多语言 Key
     */
    @Schema(title = "多语言 Key", description = "多语言 Key，目录/菜单/按钮有效。", example = "menu.system")
    private String i18nKey;

    /**
     * 路由名称
     */
    @Schema(title = "路由名称", description = "前端路由配置中使用的名称。", example = "SystemManagement")
    private String routeName;

    /**
     * 路由路径
     */
    @Schema(title = "路由路径", description = "前端访问该菜单时使用的路由路径。", example = "/system")
    private String routePath;

    /**
     * 前端组件路径
     */
    @Schema(title = "前端组件路径", description = "菜单对应的前端页面组件路径。", example = "layout")
    private String component;

    /**
     * 图标标识
     */
    @Schema(title = "图标标识", description = "前端渲染菜单图标时使用的图标标识。", example = "carbon:settings")
    private String icon;

    /**
     * 是否可见：0-隐藏 1-显示
     */
    @Schema(title = "是否可见", description = "是否可见：0 表示隐藏，1 表示显示。", example = "1")
    private Integer visible;

    /**
     * 路由缓存：0-否 1-是
     */
    @Schema(title = "路由缓存", description = "路由缓存：0 表示否，1 表示是。", example = "1")
    private Integer keepAlive;

    /**
     * 外链地址
     */
    @Schema(title = "外链地址", description = "点击菜单后跳转的外部页面地址。", example = "https://www.example.com")
    private String linkUrl;

    /**
     * 内嵌 iframe 链接
     */
    @Schema(title = "内嵌 iframe 链接", description = "菜单以内嵌页面方式打开时使用的地址。", example = "https://www.example.com/iframe")
    private String iframeUrl;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "1")
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status;

    /**
     * 子节点
     */
    @Schema(title = "子菜单", description = "当前菜单节点直接包含的子菜单列表。")
    @Builder.Default
    private List<SysAuthMenuTreeVO> children = new ArrayList<>();
}
