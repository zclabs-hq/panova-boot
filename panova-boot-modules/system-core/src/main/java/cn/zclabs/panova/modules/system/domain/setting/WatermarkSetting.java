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

import jakarta.validation.constraints.Pattern;
import lombok.Builder;

/**
 * 页面水印设置
 * <p>
 * 水印文字按开启项拼接：第一行为 {@code 姓名(账户名)@租户名}，第二行为时间；关闭的项不参与拼接
 *
 * @param enabled     是否启用
 * @param mode        水印模式：visible / blind
 * @param showName    是否显示姓名
 * @param showAccount 是否显示登录账号
 * @param showTenant  是否显示租户名称
 * @param showTime    是否显示当前时间
 * @param timeFormat  时间格式
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Builder
public record WatermarkSetting(
    boolean enabled,
    @Pattern(regexp = "visible|blind") String mode,
    boolean showName,
    boolean showAccount,
    boolean showTenant,
    boolean showTime,
    @Pattern(regexp = "YYYY-MM-DD|YYYY-MM-DD HH:mm:ss") String timeFormat) {

    /**
     * 设置组 key
     */
    public static final String SETTING_KEY = "system.watermark";

    /**
     * 获取内置默认值
     * <p>
     * 默认关闭水印；开启后默认展示姓名、租户名与时间，登录账号默认不展示
     *
     * @return {@link WatermarkSetting} 页面水印默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static WatermarkSetting defaultSetting() {
        return WatermarkSetting.builder()
            .enabled(false)
            .mode("visible")
            .showName(true)
            .showAccount(false)
            .showTenant(true)
            .showTime(true)
            .timeFormat("YYYY-MM-DD")
            .build();
    }
}
