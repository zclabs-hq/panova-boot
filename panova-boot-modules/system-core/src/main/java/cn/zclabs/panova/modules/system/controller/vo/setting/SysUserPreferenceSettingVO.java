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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 偏好设置结果
 * <p>
 * 设置中心用此结构返回平台或租户的默认值，{@code me/context} 用此结构返回合并个人偏好后的生效值
 *
 * @param themeMode           主题模式
 * @param colorScheme         完整配色方案
 * @param grayscale           灰度模式
 * @param colorWeak           色弱辨识增强
 * @param appSize             界面尺寸
 * @param fontFamily          本机字体族名称，system 表示系统默认
 * @param fontWeightMode      字重方案，standard 标准，heavier 偏粗
 * @param radius              圆角大小（rem）
 * @param layout              导航样式
 * @param navMode             导航模式：side-single / side-dual / side-strip / top-dropdown / top-single / top-dual
 * @param headerFullWidth     顶栏占满宽度，只在侧边单栏下生效
 * @param sidebarWidth        树形侧栏宽度（rem），只在有树形侧栏的导航模式下生效
 * @param sidebarDark         深色侧栏，只在浅色主题下生效
 * @param headerDark          深色顶栏，只在浅色主题下生效
 * @param locale              界面语言
 * @param searchVisible       是否显示全局搜索
 * @param multiTabVisible     是否显示多标签页
 * @param multiTabDraggable   多标签页是否允许拖拽排序
 * @param multiTabMiddleClose 多标签页是否允许中键关闭
 * @param multiTabMode        多标签页外观：button 按钮 / pill 胶囊 / card 卡片 / line 指示线
 * @param multiTabGrouped     多标签页是否按所属一级菜单分组
 * @param multiTabNumbered    多标签页是否显示快捷序号
 * @param timeZone            生效的地区时区标识
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Schema(title = "偏好设置结果", description = "接口返回的偏好设置。")
public record SysUserPreferenceSettingVO(
    @Schema(title = "主题模式", description = "light 表示浅色，dark 表示深色，system 表示跟随系统")
    String themeMode,
    @Schema(title = "配色方案", description = "界面使用的完整配色方案标识，如 classic、slate 或 blue")
    String colorScheme,
    @Schema(title = "灰度模式", description = "是否将界面显示为灰度")
    boolean grayscale,
    @Schema(title = "色弱辨识增强", description = "是否启用色弱辨识增强")
    boolean colorWeak,
    @Schema(title = "界面尺寸", description = "界面组件的尺寸档位，可选 xs、sm、md、lg、xl")
    String appSize,
    @Schema(title = "字体", description = "界面使用的本机字体族名称，system 表示系统默认字体")
    String fontFamily,
    @Schema(title = "字重方案", description = "standard 表示标准字重，heavier 表示偏粗")
    String fontWeightMode,
    @Schema(title = "圆角大小", description = "单位 rem，可取 0、0.3、0.5、0.625、0.75、1")
    double radius,
    @Schema(title = "导航样式", description = "sidebar 表示侧栏，inset 表示内嵌，floating 表示悬浮")
    String layout,
    @Schema(title = "导航模式", description = "可选 side-single、side-dual、side-strip、top-dropdown、top-single、top-dual")
    String navMode,
    @Schema(title = "顶栏占满宽度", description = "是否让顶栏占满宽度，仅在侧边单栏导航下生效")
    boolean headerFullWidth,
    @Schema(title = "树形侧栏宽度", description = "单位 rem，范围 14 至 20，步长 0.5，仅在含树形侧栏的导航模式下生效")
    double sidebarWidth,
    @Schema(title = "深色侧栏", description = "是否在浅色主题下使用深色侧栏")
    boolean sidebarDark,
    @Schema(title = "深色顶栏", description = "是否在浅色主题下使用深色顶栏")
    boolean headerDark,
    @Schema(title = "界面语言", description = "zh-CN 表示简体中文，en-US 表示英文")
    String locale,
    @Schema(title = "显示全局搜索", description = "是否在界面中显示全局搜索入口")
    boolean searchVisible,
    @Schema(title = "显示多标签页", description = "是否显示多标签页栏")
    boolean multiTabVisible,
    @Schema(title = "标签页拖拽排序", description = "是否允许拖拽调整多标签页顺序")
    boolean multiTabDraggable,
    @Schema(title = "中键关闭标签页", description = "是否允许使用鼠标中键关闭标签页")
    boolean multiTabMiddleClose,
    @Schema(title = "标签页外观", description = "button 按钮、pill 胶囊、card 卡片、line 指示线")
    String multiTabMode,
    @Schema(title = "标签页分组", description = "是否按所属一级菜单对标签页分组")
    boolean multiTabGrouped,
    @Schema(title = "标签页快捷序号", description = "是否显示标签页快捷序号，并支持 Alt 加数字切换")
    boolean multiTabNumbered,
    @Schema(title = "时区", description = "系统支持的地区时区标识或 UTC，如 Asia/Shanghai")
    String timeZone) implements Serializable {

    @Serial
    private static final long serialVersionUID = -5015220801656742163L;

}
