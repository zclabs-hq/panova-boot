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

package cn.zclabs.panova.modules.system.application.dto.user;

import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.modules.system.domain.setting.UserPreferenceSetting;
import com.fasterxml.jackson.annotation.JsonIgnore;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Pattern;

import java.io.Serial;
import java.io.Serializable;

/**
 * 当前用户的偏好变更，未提交字段保持原值，未知字段在反序列化时丢弃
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
 * @param sidebarWidth        树形侧栏宽度（rem）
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
 * @param timeZone            地区时区标识；未提交表示本次不改
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Schema(title = "当前用户偏好更新请求", description = "用于提交当前用户偏好的更新信息；仅提交变更字段。")
public record SysUserPreferenceUpdateDTO(
    @Schema(title = "主题模式", description = "light 表示浅色，dark 表示深色，system 表示跟随系统")
    @Pattern(regexp = "light|dark|system", message = "{system.user.validation.theme-mode.invalid}") String themeMode,
    @Schema(title = "配色方案", description = "界面使用的完整配色方案标识，如 classic、slate 或 blue")
    @Pattern(regexp = "classic|slate|neutral|blue|violet|rose|red|orange|yellow|stone|green|olive|teal", message = "{system.user.validation.color-scheme.invalid}") String colorScheme,
    @Schema(title = "灰度模式", description = "是否将界面显示为灰度")
    Boolean grayscale,
    @Schema(title = "色弱辨识增强", description = "是否启用色弱辨识增强")
    Boolean colorWeak,
    @Schema(title = "界面尺寸", description = "界面组件的尺寸档位，可选 xs、sm、md、lg、xl")
    @Pattern(regexp = "xs|sm|md|lg|xl", message = "{system.user.validation.app-size.invalid}") String appSize,
    @Schema(title = "字体", description = "界面使用的本机字体族名称，system 表示系统默认字体")
    @Pattern(regexp = UserPreferenceSetting.FONT_FAMILY_PATTERN, message = "{system.user.validation.font-family.invalid}") String fontFamily,
    @Schema(title = "字重方案", description = "standard 表示标准字重，heavier 表示偏粗")
    @Pattern(regexp = "standard|heavier", message = "{system.user.validation.font-weight-mode.invalid}") String fontWeightMode,
    @Schema(title = "圆角大小", description = "单位 rem，仅允许 0、0.3、0.5、0.625、0.75、1")
    Double radius,
    @Schema(title = "导航样式", description = "sidebar 表示侧栏，inset 表示内嵌，floating 表示悬浮")
    @Pattern(regexp = "sidebar|inset|floating", message = "{system.user.validation.layout.invalid}") String layout,
    @Schema(title = "导航模式", description = "可选 side-single、side-dual、side-strip、top-dropdown、top-single、top-dual")
    @Pattern(regexp = "side-single|side-dual|side-strip|top-dropdown|top-single|top-dual", message = "{system.user.validation.nav-mode.invalid}") String navMode,
    @Schema(title = "顶栏占满宽度", description = "是否让顶栏占满宽度，仅在侧边单栏导航下生效")
    Boolean headerFullWidth,
    @Schema(title = "树形侧栏宽度", description = "单位 rem，范围 14 至 20，步长 0.5，仅在含树形侧栏的导航模式下生效")
    Double sidebarWidth,
    @Schema(title = "深色侧栏", description = "是否在浅色主题下使用深色侧栏")
    Boolean sidebarDark,
    @Schema(title = "深色顶栏", description = "是否在浅色主题下使用深色顶栏")
    Boolean headerDark,
    @Schema(title = "界面语言", description = "zh-CN 表示简体中文，en-US 表示英文")
    @Pattern(regexp = "zh-CN|en-US", message = "{system.user.validation.locale.invalid}") String locale,
    @Schema(title = "显示全局搜索", description = "是否在界面中显示全局搜索入口")
    Boolean searchVisible,
    @Schema(title = "显示多标签页", description = "是否显示多标签页栏")
    Boolean multiTabVisible,
    @Schema(title = "标签页拖拽排序", description = "是否允许拖拽调整多标签页顺序")
    Boolean multiTabDraggable,
    @Schema(title = "中键关闭标签页", description = "是否允许使用鼠标中键关闭标签页")
    Boolean multiTabMiddleClose,
    @Schema(title = "标签页外观", description = "button 按钮、pill 胶囊、card 卡片、line 指示线")
    @Pattern(regexp = "button|pill|card|line", message = "{system.user.validation.multi-tab-mode.invalid}") String multiTabMode,
    @Schema(title = "标签页分组", description = "是否按所属一级菜单对标签页分组")
    Boolean multiTabGrouped,
    @Schema(title = "标签页快捷序号", description = "是否显示标签页快捷序号，并支持 Alt 加数字切换")
    Boolean multiTabNumbered,
    @Schema(title = "时区", description = "系统支持的地区时区标识或 UTC，如 Asia/Shanghai；未提交时保持原值")
    String timeZone) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6145226854988775524L;

    /**
     * 由 Bean Validation 隐式调用
     * 圆角必须命中预设档位；未提交（null）表示本次不变更该字段，直接放行
     *
     * @return {@code boolean} 是否为预设档位
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.user.validation.radius.invalid}")
    public boolean isRadiusPreset() {
        return radius == null || UserPreferenceSetting.RADIUS_PRESETS.contains(radius);
    }

    /**
     * 由 Bean Validation 隐式调用
     * 侧栏宽度必须在上下限之间且落在步长上；未提交（null）表示本次不变更该字段，直接放行
     *
     * @return {@code boolean} 宽度可保存或未提交时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.user.validation.sidebar-width.invalid}")
    public boolean isSidebarWidthValid() {
        return sidebarWidth == null || UserPreferenceSetting.isSidebarWidthAllowed(sidebarWidth);
    }

    /**
     * 由 Bean Validation 隐式调用
     * 未提交时区表示本次不改；提交后必须是选项里的地区时区标识或 UTC
     *
     * @return {@code boolean} 时区可保存或未提交时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.user.validation.time-zone.invalid}")
    public boolean isTimeZoneSupported() {
        return timeZone == null || TimeZones.isSupportedZoneId(timeZone);
    }
}
