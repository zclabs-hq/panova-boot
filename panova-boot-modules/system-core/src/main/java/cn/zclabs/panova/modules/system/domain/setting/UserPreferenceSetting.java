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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.common.util.LocaleUtils;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.Builder;

import java.util.Set;

/**
 * 界面偏好的默认值，按代码默认、平台、租户、个人顺序合并
 * 个人仅保存显式修改字段
 *
 * @param themeMode           主题模式：light / dark / system
 * @param colorScheme         完整配色方案
 * @param grayscale           灰度模式
 * @param colorWeak           色弱辨识增强
 * @param appSize             界面尺寸：xs / sm / md / lg / xl
 * @param fontFamily          本机字体族名称，system 表示系统默认
 * @param fontWeightMode      字重方案，standard 标准，heavier 偏粗
 * @param radius              圆角大小（rem），仅允许预设档位
 * @param layout              导航样式：sidebar / inset / floating
 * @param navMode             导航模式：side-single / side-dual / side-strip / top-dropdown / top-single / top-dual
 * @param headerFullWidth     顶栏占满宽度，只在侧边单栏下生效
 * @param sidebarWidth        树形侧栏宽度（rem），只在有树形侧栏的导航模式下生效，取值见 {@link #isSidebarWidthAllowed(double)}
 * @param sidebarDark         深色侧栏，只在浅色主题下生效
 * @param headerDark          深色顶栏，只在浅色主题下生效
 * @param locale              界面语言
 * @param searchVisible       是否显示全局搜索
 * @param multiTabVisible     是否显示多标签页
 * @param multiTabDraggable   多标签页是否允许拖拽排序
 * @param multiTabMiddleClose 多标签页是否允许中键关闭
 * @param multiTabMode        多标签页外观：button 按钮 / pill 胶囊 / card 卡片 / line 指示线
 * @param multiTabGrouped     多标签页是否按所属一级菜单分组
 * @param multiTabNumbered    多标签页是否显示快捷序号，并支持 Alt 加数字切换
 * @param timeZone            地区时区标识，例如 Asia/Shanghai；默认工厂填入 {@link TimeZones#DEFAULT_ID}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-07
 */
@Builder
public record UserPreferenceSetting(
    @Pattern(regexp = "light|dark|system") String themeMode,
    @Pattern(regexp = "classic|slate|neutral|blue|violet|rose|red|orange|yellow|stone|green|olive|teal") String colorScheme,
    boolean grayscale,
    boolean colorWeak,
    @Pattern(regexp = "xs|sm|md|lg|xl") String appSize,
    @NotBlank(message = "{system.user.validation.font-family.invalid}")
    @Pattern(regexp = UserPreferenceSetting.FONT_FAMILY_PATTERN, message = "{system.user.validation.font-family.invalid}") String fontFamily,
    @NotBlank(message = "{system.user.validation.font-weight-mode.invalid}")
    @Pattern(regexp = "standard|heavier", message = "{system.user.validation.font-weight-mode.invalid}") String fontWeightMode,
    double radius,
    @Pattern(regexp = "sidebar|inset|floating") String layout,
    @Pattern(regexp = "side-single|side-dual|side-strip|top-dropdown|top-single|top-dual") String navMode,
    boolean headerFullWidth,
    double sidebarWidth,
    boolean sidebarDark,
    boolean headerDark,
    @Pattern(regexp = "zh-CN|en-US") String locale,
    boolean searchVisible,
    boolean multiTabVisible,
    boolean multiTabDraggable,
    boolean multiTabMiddleClose,
    @Pattern(regexp = "button|pill|card|line") String multiTabMode,
    boolean multiTabGrouped,
    boolean multiTabNumbered,
    String timeZone) {

    /**
     * 设置组 key
     */
    public static final String SETTING_KEY = "system.user_preference";

    /**
     * 字体族只接受名称字符，限制长度并排除样式和 HTML 片段
     */
    public static final String FONT_FAMILY_PATTERN = "[\\p{L}\\p{M}\\p{N}._()+-][\\p{L}\\p{M}\\p{N} ._()+-]{0,99}";

    /**
     * 圆角允许的预设档位（rem），与前端选择器提供的档位一致；个人偏好提交时按同一组档位校验
     */
    public static final Set<Double> RADIUS_PRESETS = Set.of(0D, 0.3D, 0.5D, 0.625D, 0.75D, 1D);

    /**
     * 树形侧栏宽度下限（rem），与前端滑块一致
     */
    private static final double SIDEBAR_WIDTH_MIN = 14D;

    /**
     * 树形侧栏宽度上限（rem），与前端滑块一致
     */
    private static final double SIDEBAR_WIDTH_MAX = 20D;

    /**
     * 树形侧栏宽度步长（rem），与前端滑块一致
     */
    private static final double SIDEBAR_WIDTH_STEP = 0.5D;

    /**
     * 由 Bean Validation 隐式调用
     * 圆角必须命中预设档位；radius 为数值组件，无法用 {@code @Pattern} 约束，改用布尔属性校验
     *
     * @return {@code boolean} 是否为预设档位
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.user.validation.radius.invalid}")
    public boolean isRadiusPreset() {
        return RADIUS_PRESETS.contains(radius);
    }

    /**
     * 由 Bean Validation 隐式调用
     * 侧栏宽度必须在上下限之间且落在步长上
     *
     * @return {@code boolean} 宽度可保存时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.user.validation.sidebar-width.invalid}")
    public boolean isSidebarWidthValid() {
        return isSidebarWidthAllowed(sidebarWidth);
    }

    /**
     * 判断侧栏宽度是否在上下限之间且落在步长上，设置组和个人偏好更新请求共用
     *
     * @param width 侧栏宽度（rem）
     * @return {@code boolean} 宽度可保存时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    public static boolean isSidebarWidthAllowed(double width) {
        if (width < SIDEBAR_WIDTH_MIN || width > SIDEBAR_WIDTH_MAX) {
            return false;
        }
        return (width - SIDEBAR_WIDTH_MIN) % SIDEBAR_WIDTH_STEP == 0;
    }

    /**
     * 由 Bean Validation 隐式调用
     * 时区必须是选项里的标识；没填或写成偏移量、短名都算不通过
     *
     * @return {@code boolean} 标识在选项中时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.user.validation.time-zone.invalid}")
    public boolean isTimeZoneSupported() {
        return TimeZones.isSupportedZoneId(timeZone);
    }

    /**
     * 返回服务端偏好的内置默认值，登录后以前端用户上下文中的合并结果为准
     *
     * @return {@link UserPreferenceSetting} 偏好设置默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-07
     */
    public static UserPreferenceSetting defaultSetting() {
        return UserPreferenceSetting.builder()
            .themeMode("light")
            .colorScheme("classic")
            .grayscale(false)
            .colorWeak(false)
            .appSize("md")
            .fontFamily("system")
            .fontWeightMode("standard")
            .radius(0.625D)
            .layout("floating")
            .navMode("side-single")
            .headerFullWidth(false)
            .sidebarWidth(15.5D)
            .sidebarDark(true)
            .headerDark(false)
            .locale(LocaleUtils.DEFAULT_TAG)
            .searchVisible(true)
            .multiTabVisible(true)
            .multiTabDraggable(false)
            .multiTabMiddleClose(false)
            .multiTabMode("button")
            .multiTabGrouped(false)
            .multiTabNumbered(false)
            .timeZone(TimeZones.DEFAULT_ID)
            .build();
    }
}
