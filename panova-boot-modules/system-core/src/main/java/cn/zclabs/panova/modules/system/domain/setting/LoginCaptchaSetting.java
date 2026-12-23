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

import cn.zclabs.panova.modules.system.domain.enums.LoginCaptchaType;
import jakarta.validation.constraints.*;
import lombok.Builder;

import java.time.Duration;
import java.util.List;

/**
 * 平台登录人机验证策略，开启时校验浏览器计算结果，失败达阈值后追加行为验证码，关闭不影响登录锁定
 * 账号失败计数与锁定共用，IP 按独立窗口计数；验证码阈值应小于账号锁定阈值
 *
 * @param enabled                 是否开启登录人机验证
 * @param powMaxNumber            安全校验计数器上限，数值越大客户端计算越慢
 * @param powTtlMinutes           安全校验参数有效期（分钟）
 * @param accountCaptchaThreshold 同一账号失败达到该次数后要求行为验证码
 * @param ipCaptchaThreshold      同一 IP 失败达到该次数后要求行为验证码，防范用同一个密码尝试很多账号
 * @param ipFailureWindowMinutes  IP 失败次数的统计窗口（分钟），从该 IP 第一次失败开始计时
 * @param desktopCaptchaTypes     PC 端启用的验证码类型，生成时从中随机选一种
 * @param mobileCaptchaTypes      移动端启用的验证码类型，生成时从中随机选一种；拖动类在部分手机上会触发侧滑返回，默认只用文字点选
 * @param passTokenTtlMinutes     通过验证码后 {@code captchaToken} 的有效期（分钟）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Builder
public record LoginCaptchaSetting(
    boolean enabled,
    @Min(1000) @Max(1000000) int powMaxNumber,
    @Min(1) @Max(30) int powTtlMinutes,
    @Min(1) @Max(100) int accountCaptchaThreshold,
    @Min(1) @Max(1000) int ipCaptchaThreshold,
    @Min(1) @Max(1440) int ipFailureWindowMinutes,
    @NotEmpty @Size(max = 4) List<@NotNull LoginCaptchaType> desktopCaptchaTypes,
    @NotEmpty @Size(max = 4) List<@NotNull LoginCaptchaType> mobileCaptchaTypes,
    @Min(1) @Max(10) int passTokenTtlMinutes) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.login_captcha_policy";

    /**
     * 返回内置登录人机验证策略
     *
     * @return {@link LoginCaptchaSetting} 默认登录人机验证策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public static LoginCaptchaSetting defaultSetting() {
        return LoginCaptchaSetting.builder()
            .enabled(true)
            .powMaxNumber(100000)
            .powTtlMinutes(5)
            .accountCaptchaThreshold(3)
            .ipCaptchaThreshold(10)
            .ipFailureWindowMinutes(15)
            .desktopCaptchaTypes(List.of(LoginCaptchaType.SLIDER, LoginCaptchaType.ROTATE))
            .mobileCaptchaTypes(List.of(LoginCaptchaType.WORD_IMAGE_CLICK))
            .passTokenTtlMinutes(2)
            .build();
    }

    /**
     * 返回指定终端启用的验证码类型
     *
     * @param mobile 是否为移动端
     * @return {@link List} 该终端启用的验证码类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public List<LoginCaptchaType> captchaTypesFor(boolean mobile) {
        return mobile ? mobileCaptchaTypes : desktopCaptchaTypes;
    }

    /**
     * 返回安全校验参数有效期
     *
     * @return {@link Duration} 安全校验参数有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Duration powTtl() {
        return Duration.ofMinutes(powTtlMinutes);
    }

    /**
     * 返回 IP 失败次数的统计窗口
     *
     * @return {@link Duration} 从该 IP 第一次失败开始计时的窗口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Duration ipFailureWindow() {
        return Duration.ofMinutes(ipFailureWindowMinutes);
    }

    /**
     * 返回 {@code captchaToken} 的有效期
     *
     * @return {@link Duration} 通过验证码后令牌的有效期
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-14
     */
    public Duration passTokenTtl() {
        return Duration.ofMinutes(passTokenTtlMinutes);
    }
}
