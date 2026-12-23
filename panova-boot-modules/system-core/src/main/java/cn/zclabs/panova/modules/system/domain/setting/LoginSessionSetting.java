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

import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import com.fasterxml.jackson.annotation.JsonIgnore;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Builder;

import java.time.Duration;

/**
 * 按登录端限制活跃会话数和有效期，超限时替换最早会话
 * 浏览器按“记住我”选择有效期，每次刷新重新计时，刷新令牌使用相同有效期
 *
 * @param webMaxSessions              浏览器端同端最大在线数；{@value #UNLIMITED} 表示不限制
 * @param webRetentionMinutes         浏览器端勾选“记住我”后的免登录保持时长（分钟，即刷新令牌有效期）
 * @param webSessionMinutes           浏览器端未勾选“记住我”时的会话时长（分钟），超过 {@code webRetentionMinutes} 时按后者计算
 * @param mobileAppMaxSessions        移动端 App 同端最大在线数；{@value #UNLIMITED} 表示不限制
 * @param mobileAppRetentionMinutes   移动端 App 免登录保持时长（分钟，即刷新令牌有效期）
 * @param miniProgramMaxSessions      小程序端同端最大在线数；{@value #UNLIMITED} 表示不限制
 * @param miniProgramRetentionMinutes 小程序端免登录保持时长（分钟，即刷新令牌有效期）
 * @param pdaAppMaxSessions           PDA 端同端最大在线数；{@value #UNLIMITED} 表示不限制
 * @param pdaAppRetentionMinutes      PDA 端免登录保持时长（分钟，即刷新令牌有效期）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-21
 */
@Builder
public record LoginSessionSetting(
    @Min(-1) @Max(50) int webMaxSessions,
    @Min(60) @Max(MAX_MINUTES) int webRetentionMinutes,
    @Min(60) @Max(MAX_MINUTES) int webSessionMinutes,
    @Min(-1) @Max(50) int mobileAppMaxSessions,
    @Min(60) @Max(MAX_MINUTES) int mobileAppRetentionMinutes,
    @Min(-1) @Max(50) int miniProgramMaxSessions,
    @Min(60) @Max(MAX_MINUTES) int miniProgramRetentionMinutes,
    @Min(-1) @Max(50) int pdaAppMaxSessions,
    @Min(60) @Max(MAX_MINUTES) int pdaAppRetentionMinutes) {

    /**
     * 登录会话安全策略在设置系统中的唯一键
     */
    public static final String SETTING_KEY = "security.login_session_policy";

    /**
     * 表示不限制登录端的活跃会话数
     */
    public static final int UNLIMITED = -1;

    /**
     * 免登录时长和会话时长的上限，单位为分钟，取一年
     */
    public static final int MAX_MINUTES = 525600;

    /**
     * 返回各登录端的内置会话数及有效期策略
     *
     * @return {@link LoginSessionSetting} 默认登录会话策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public static LoginSessionSetting defaultSetting() {
        return LoginSessionSetting.builder()
            .webMaxSessions(5)
            .webRetentionMinutes(10080)
            .webSessionMinutes(1440)
            .mobileAppMaxSessions(1)
            .mobileAppRetentionMinutes(43200)
            .miniProgramMaxSessions(1)
            .miniProgramRetentionMinutes(43200)
            .pdaAppMaxSessions(1)
            .pdaAppRetentionMinutes(10080)
            .build();
    }

    /**
     * 返回指定登录端的最大活跃会话数
     *
     * @param device 登录端类型
     * @return {@code int} 该端最大在线数；{@value #UNLIMITED} 表示不限制
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public int maxSessionsFor(LoginDevice device) {
        return switch (device) {
            case WEB -> webMaxSessions;
            case MOBILE_APP -> mobileAppMaxSessions;
            case MINI_PROGRAM -> miniProgramMaxSessions;
            case PDA_APP -> pdaAppMaxSessions;
        };
    }

    /**
     * 判断指定登录端是否不限制活跃会话数
     *
     * @param device 登录端类型
     * @return {@code boolean} true 表示该端不限制在线数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public boolean isUnlimitedFor(LoginDevice device) {
        return maxSessionsFor(device) == UNLIMITED;
    }

    /**
     * 返回指定登录端的免登录时长；浏览器端为勾选“记住我”后的时长，签发令牌时按 {@link #sessionTtl} 取值
     *
     * @param device 登录端类型
     * @return {@link Duration} 该端免登录保持时长
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public Duration retentionTtl(LoginDevice device) {
        int minutes = switch (device) {
            case WEB -> webRetentionMinutes;
            case MOBILE_APP -> mobileAppRetentionMinutes;
            case MINI_PROGRAM -> miniProgramRetentionMinutes;
            case PDA_APP -> pdaAppRetentionMinutes;
        };
        return Duration.ofMinutes(minutes);
    }

    /**
     * 计算会话及刷新令牌有效期，浏览器未记住登录时取两种配置中较短的时长
     *
     * @param device     登录端类型
     * @param rememberMe 会话是否记住登录
     * @return {@link Duration} 刷新令牌有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public Duration sessionTtl(LoginDevice device, boolean rememberMe) {
        if (device != LoginDevice.WEB || rememberMe) {
            return retentionTtl(device);
        }
        return Duration.ofMinutes(Math.min(webSessionMinutes, webRetentionMinutes));
    }

    /**
     * 返回所有登录端中最长的免登录时长；用户上下文缓存不区分登录端，缓存有效期需覆盖最长会话
     *
     * @return {@link Duration} 各端免登录保持时长的最大值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    public Duration maxRetentionTtl() {
        int maxMinutes = Math.max(Math.max(webRetentionMinutes, mobileAppRetentionMinutes),
            Math.max(miniProgramRetentionMinutes, pdaAppRetentionMinutes));
        return Duration.ofMinutes(maxMinutes);
    }

    /**
     * 由 Bean Validation 隐式调用
     * 校验各端同端在线数只能是不限制或正整数，避免零值导致登录时无法计算应淘汰的会话数量
     *
     * @return {@code boolean} true 表示配置值合法
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    @JsonIgnore
    @SuppressWarnings("unused")
    @AssertTrue(message = "{system.setting.policy.validation.device-session-count.invalid}")
    public boolean isSessionLimitValid() {
        return isLimitValid(webMaxSessions) && isLimitValid(mobileAppMaxSessions)
            && isLimitValid(miniProgramMaxSessions) && isLimitValid(pdaAppMaxSessions);
    }

    /**
     * 校验会话数限制是否为不限制或正整数
     *
     * @param maxSessions 会话数限制
     * @return {@code boolean} 配置值是否合法
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-21
     */
    private static boolean isLimitValid(int maxSessions) {
        return maxSessions == UNLIMITED || maxSessions > 0;
    }
}
