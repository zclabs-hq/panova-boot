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
import lombok.Builder;

import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;

/**
 * 仅平台可修改的全局密码策略，保存时按字段注解校验
 * 密码以 SHA-256 摘要提交，后端无法校验明文长度和字符要求，这两项仅由前端校验
 *
 * @param minLength               密码最小长度
 * @param requireUppercase        是否必须包含大写字母
 * @param requireLowercase        是否必须包含小写字母
 * @param requireNumber           是否必须包含数字
 * @param requireSymbol           是否必须包含符号
 * @param expireDays              密码有效期天数；0 表示永不过期
 * @param expireRemindDays        密码到期前提前提醒的天数；进入该窗口后登录时提示用户尽快修改，每日任务也推送提醒；有效期为 0（永不过期）时该值不生效
 * @param requireChangeAfterReset 管理员重置密码后，是否要求用户下次登录先修改密码
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Builder
public record PasswordSetting(
    @Min(6) @Max(32) int minLength,
    boolean requireUppercase,
    boolean requireLowercase,
    boolean requireNumber,
    boolean requireSymbol,
    @Min(0) @Max(365) int expireDays,
    @Min(0) @Max(365) int expireRemindDays,
    boolean requireChangeAfterReset) {

    /**
     * 设置组标识，注册表和数据库定义以此为准
     */
    public static final String SETTING_KEY = "security.password_policy";

    /**
     * 返回内置默认密码策略
     * 默认要求大小写字母与数字，拒绝纯数字或纯字母密码
     *
     * @return {@link PasswordSetting} 默认密码策略实例
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public static PasswordSetting defaultSetting() {
        return PasswordSetting.builder()
            .minLength(8)
            .requireUppercase(true)
            .requireLowercase(true)
            .requireNumber(true)
            .requireSymbol(false)
            .expireDays(90)
            .expireRemindDays(7)
            .requireChangeAfterReset(false)
            .build();
    }

    /**
     * 校验提醒天数不超过密码有效期，有效期为 0 时不限制
     *
     * @return {@code boolean} true 表示配置值合法
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.setting.policy.validation.expiry-reminder.exceeds-validity}")
    public boolean isRemindWithinExpire() {
        return expireDays == 0 || expireRemindDays <= expireDays;
    }

    /**
     * 计算密码到期状态，登录和提醒任务共用；永不过期时不调用
     *
     * @param anchor 密码起算时间，最近改密时间，历史用户没有改密记录时为建号时间
     * @param now    当前时间
     * @return {@link Expiry} 到期时间与剩余天数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Expiry expiryOf(Instant anchor, Instant now) {
        long daysRemaining = expireDays - Duration.between(anchor, now).toDays();
        return new Expiry(anchor.plus(expireDays, ChronoUnit.DAYS), daysRemaining);
    }

    /**
     * 计算密码进入提醒窗口的起算时间上限，供仓储筛选待提醒用户
     *
     * @param now 当前时间
     * @return {@link Instant} 起算时间上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Instant remindAnchorBefore(Instant now) {
        return now.minus(expireDays - expireRemindDays, ChronoUnit.DAYS);
    }

    /**
     * 密码到期状态，由 {@link #expiryOf(Instant, Instant)} 算出
     *
     * @param expireAt      到期时间点，起算时间加上有效期
     * @param daysRemaining 剩余整天数，有效期减去起算时间到当前时间经过的整天数；已过期时为 0 或负数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public record Expiry(Instant expireAt, long daysRemaining) {

        /**
         * 是否已过期：剩余不足一整天即视为过期，与登录时强制改密的判定相同
         *
         * @return {@code boolean} 已过期为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-03-14
         */
        public boolean expired() {
            return daysRemaining <= 0;
        }
    }
}
