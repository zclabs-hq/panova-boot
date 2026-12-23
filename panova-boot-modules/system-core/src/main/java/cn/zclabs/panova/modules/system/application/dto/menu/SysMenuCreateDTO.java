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

import cn.zclabs.panova.common.enums.CommonStatus;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.common.tree.FlatTreeBuilder;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.modules.system.api.enums.MenuType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 菜单创建请求对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@Schema(title = "菜单创建请求", description = "用于提交菜单的创建信息。")
public class SysMenuCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -3873952443271143942L;

    /**
     * 父节点 ID，顶级菜单为 {@link FlatTreeBuilder#ROOT_PARENT_ID}
     */
    @Schema(title = "父节点 ID", description = "父节点 ID；传 0 表示顶级节点。", example = "0")
    private Long parentId = FlatTreeBuilder.ROOT_PARENT_ID;

    /**
     * 菜单名称
     */
    @NotBlank(message = "{system.menu.validation.name.required}")
    @Schema(title = "菜单名称", description = "用于展示和识别菜单的名称。", example = "用户管理")
    private String name;

    /**
     * 顶层菜单分组 Label，仅顶层目录/菜单生效
     */
    @Schema(title = "顶层菜单分组 Label", description = "顶层目录或菜单在导航栏中显示的分组标签。", example = "nav.menu")
    private String groupLabel;

    /**
     * 菜单类型，取值见 {@link MenuType}
     */
    @NotNull(message = "{system.menu.validation.type.required}")
    @Schema(title = "菜单类型", description = "菜单类型：0 表示目录(M)，1 表示菜单(C)，2 表示按钮(F)。", example = "1")
    private Integer type;

    /**
     * 多语言 Key，目录/菜单/按钮有效
     */
    @Schema(title = "多语言 Key", description = "多语言 Key，目录/菜单/按钮有效。", example = "menu.user")
    private String i18nKey;

    /**
     * 路由名称，前端唯一标识，目录/菜单有效
     */
    @Schema(title = "路由名称", description = "前端用于唯一识别该菜单路由的名称。", example = "UserManagement")
    private String routeName;

    /**
     * 路由路径，目录/菜单有效
     */
    @Schema(title = "路由路径", description = "前端访问该菜单时使用的路由路径。", example = "/system/user")
    private String routePath;

    /**
     * 前端组件路径，菜单有效
     */
    @Schema(title = "前端组件路径", description = "菜单对应的前端页面组件路径，目录和按钮不使用该值。", example = "system/user/index")
    private String component;

    /**
     * 图标标识，目录/菜单有效
     */
    @Schema(title = "图标标识", description = "前端渲染菜单图标时使用的图标标识。", example = "ep:user")
    private String icon;

    /**
     * 是否可见：0-隐藏 1-显示
     */
    @Schema(title = "是否可见", description = "是否可见：0 表示隐藏，1 表示显示。", example = "1")
    private Integer visible = FlagUtils.toValue(true);

    /**
     * 路由缓存：0-否 1-是
     */
    @Schema(title = "路由缓存", description = "路由缓存：0 表示否，1 表示是。", example = "0")
    private Integer keepAlive = FlagUtils.toValue(false);

    /**
     * 外链地址
     */
    @Schema(title = "外链地址", description = "点击菜单后跳转的外部页面地址。", example = "https://example.com")
    private String linkUrl;

    /**
     * 内嵌 iframe 链接
     */
    @Schema(title = "内嵌 iframe 链接", description = "菜单以内嵌页面方式打开时使用的地址。", example = "https://example.com/embed")
    private String iframeUrl;

    /**
     * 权限标识，按钮有效
     */
    @Schema(title = "权限标识", description = "按钮执行鉴权时使用的权限标识，目录和菜单不使用该值。", example = "system:user:list")
    private String permission;

    /**
     * 排序值
     */
    @Schema(title = "排序值", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "0")
    private Integer sort = 0;

    /**
     * 状态：0-禁用 1-启用
     */
    @Schema(title = "状态", description = "状态：0 表示禁用，1 表示启用。", example = "1")
    private Integer status = CommonStatus.ENABLED.getCode();

    /**
     * 菜单可用域集合：1-平台 / 2-租户，可多选；默认仅租户域，空集合表示任何域都不展示
     */
    @Schema(title = "菜单可用域集合", description = "菜单可用域集合：1 表示平台，2 表示租户，可多选。", example = "[2]")
    private List<Integer> domains = List.of(WorkspaceType.TENANT.getCode());

    /**
     * 所属前端插件标识（对应前端 PanovaPlugin.id），为空表示宿主核心菜单
     */
    @Size(max = 64, message = "{system.menu.validation.plugin-id.max-length}")
    @Schema(title = "所属前端插件标识", description = "对应前端 PanovaPlugin.id；留空表示宿主核心菜单。", example = "workflow")
    private String pluginId;
}
