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
 * 验证码发送策略，对应 {@code security.verify_code_policy} 设置组；验证码登录发生在进入租户之前，只按平台值生效
 * <p>
 * 登录、绑定和验证身份三种用途共用这一组限制；每日次数按渠道和地址合计各用途，从第一次发送起算 24 小时，到期后重新计数
 *
 * @param ttlMinutes          验证码有效期（分钟）
 * @param resendSeconds       同一目标两次发送的最小间隔（秒）
 * @param maxAttempts         输错达到次数后验证码作废
 * @param dailyLimitPerTarget 同一目标每天最多发送次数
 * @param dailyLimitPerIp     同一 IP 每天最多发送次数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public record VerifyCodeSetting(
    @Min(1) @Max(30) int ttlMinutes,
    @Min(30) @Max(600) int resendSeconds,
    @Min(1) @Max(10) int maxAttempts,
    @Min(1) @Max(100) int dailyLimitPerTarget,
    @Min(1) @Max(10000) int dailyLimitPerIp) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.verify_code_policy";

    /**
     * 返回内置默认策略：有效期 5 分钟，60 秒后可重发，输错 5 次作废，同一目标每天 10 次，同一 IP 每天 500 次
     * <p>
     * IP 上限按公司出口 IP 被几百人共用来定，能挡住单台机器批量发送，又不影响正常登录
     *
     * @return {@link VerifyCodeSetting} 默认验证码策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static VerifyCodeSetting defaultSetting() {
        return new VerifyCodeSetting(5, 60, 5, 10, 500);
    }

    /**
     * 返回验证码有效期
     *
     * @return {@link Duration} 有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public Duration ttl() {
        return Duration.ofMinutes(ttlMinutes);
    }

    /**
     * 返回同一目标两次发送的最小间隔
     *
     * @return {@link Duration} 重发间隔
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public Duration resendInterval() {
        return Duration.ofSeconds(resendSeconds);
    }
}
