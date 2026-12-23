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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

import java.time.Duration;

/**
 * 登录失败锁定策略，对应 {@code security.login_lock_policy} 设置组；登录时还不知道要进入哪个租户，所以只按平台值生效
 * <p>
 * 同一登录身份的凭据校验失败按连续次数累计：每次失败都重新计时，保留 {@code failureWindowMinutes} 分钟，登录身份启用且密码校验通过后清零，锁定不清零
 * 连续失败次数每达到 {@code maxFailures} 的整数倍就锁定一次，锁定期间不校验密码：
 * 第一次锁定 {@code lockMinutes} 分钟，之后每次翻倍，最长 {@code maxLockMinutes} 分钟
 * 例如按默认值，连续错 5 次锁 15 分钟，错满 10 次锁 30 分钟，错满 15 次锁 1 小时，依此类推，最长 24 小时
 *
 * @param failureWindowMinutes 连续失败次数的保留时长（分钟），每次失败重新计时
 * @param maxFailures          每连续失败多少次锁定一次
 * @param lockMinutes          第一次锁定的时长（分钟），之后每次翻倍
 * @param maxLockMinutes       锁定时长上限（分钟），翻倍后不超过该值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
public record LoginLockSetting(
    @Min(1) @Max(10080) int failureWindowMinutes,
    @Min(3) @Max(100) int maxFailures,
    @Min(1) @Max(1440) int lockMinutes,
    @Min(1) @Max(10080) int maxLockMinutes) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.login_lock_policy";

    /**
     * 返回内置默认策略：连续失败次数保留 24 小时，每连续失败 5 次锁定一次，第一次锁 15 分钟，之后翻倍，最长 24 小时
     *
     * @return {@link LoginLockSetting} 默认登录失败锁定策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public static LoginLockSetting defaultSetting() {
        return new LoginLockSetting(1440, 5, 15, 1440);
    }

    /**
     * 返回连续失败次数的保留时长
     *
     * @return {@link Duration} 保留时长，每次失败重新计时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Duration failureWindow() {
        return Duration.ofMinutes(failureWindowMinutes);
    }

    /**
     * 返回第一次锁定的时长
     *
     * @return {@link Duration} 第一次锁定的时长
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Duration lockDuration() {
        return Duration.ofMinutes(lockMinutes);
    }

    /**
     * 返回锁定时长上限
     *
     * @return {@link Duration} 翻倍后的锁定时长不超过该值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Duration maxLockDuration() {
        return Duration.ofMinutes(maxLockMinutes);
    }

    /**
     * 锁定时长上限不能小于第一次锁定的时长，否则翻倍规则没有意义
     *
     * @return {@code boolean} 上限不小于第一次锁定的时长时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.setting.policy.validation.lock-duration.exceeds-max}")
    public boolean isLockWithinMax() {
        return maxLockMinutes >= lockMinutes;
    }
}
