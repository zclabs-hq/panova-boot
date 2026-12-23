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

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.Duration;

/**
 * 平台代入安全策略，令牌不可刷新，过期后须重新发起，时长单位为分钟
 *
 * @param tokenTtlMinutes 代入令牌有效时长（分钟）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
public record ImpersonationSetting(
    @Min(5) @Max(43200) int tokenTtlMinutes) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.impersonation_policy";

    /**
     * 返回内置默认策略；代入令牌默认有效 120 分钟
     *
     * @return {@link ImpersonationSetting} 默认代入安全策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public static ImpersonationSetting defaultSetting() {
        return new ImpersonationSetting(120);
    }

    /**
     * 返回代入令牌有效期，用于签发令牌、计算会话超时时间和提示条倒计时
     *
     * @return {@link Duration} 代入令牌有效时长
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public Duration tokenTtl() {
        return Duration.ofMinutes(tokenTtlMinutes);
    }
}
