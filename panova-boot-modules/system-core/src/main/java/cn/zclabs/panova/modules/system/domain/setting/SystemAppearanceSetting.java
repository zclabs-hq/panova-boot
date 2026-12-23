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

import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.apache.commons.lang3.StringUtils;

/**
 * 系统外观设置
 * <p>
 * {@code copyrightText} 中的 {@code {year}} 为年份占位符，由前端渲染时替换为当前年份，避免年份被固化
 *
 * @param systemTitle   系统标题
 * @param copyrightText 版权信息
 * @param showCopyright 是否展示版权信息
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public record SystemAppearanceSetting(
    @NotBlank @Size(max = 64) String systemTitle,
    @Size(max = 128) String copyrightText,
    boolean showCopyright) {

    /**
     * 设置组 key
     */
    public static final String SETTING_KEY = "system.appearance";

    /**
     * 获取内置默认值
     *
     * @return {@link SystemAppearanceSetting} 系统外观默认值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public static SystemAppearanceSetting defaultSetting() {
        return new SystemAppearanceSetting("Panova", "Copyright © {year} Panova. All Rights Reserved.", true);
    }

    /**
     * 由 Bean Validation 隐式调用
     * 启用版权展示时版权信息不能为空；关闭展示时不约束，避免出现“展示版权但内容为空”的不一致状态
     *
     * @return {@code boolean} 版权信息与展示开关是否一致
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.setting.policy.validation.copyright.required-when-enabled}")
    public boolean isCopyrightConsistent() {
        return !showCopyright || StringUtils.isNotBlank(copyrightText);
    }
}
