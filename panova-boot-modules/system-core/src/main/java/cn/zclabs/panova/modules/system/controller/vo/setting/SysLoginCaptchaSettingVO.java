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

package cn.zclabs.panova.modules.system.controller.vo.setting;

import cn.zclabs.panova.modules.system.domain.enums.LoginCaptchaType;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 登录人机验证策略结果：返回开关、安全校验参数、要求行为验证码的失败阈值、PC 端和移动端的验证码类型以及通行令牌有效期
 *
 * @param enabled                 是否开启登录人机验证
 * @param powMaxNumber            安全校验计数器上限
 * @param powTtlMinutes           安全校验参数有效期（分钟）
 * @param accountCaptchaThreshold 同一账号失败达到该次数后要求行为验证码
 * @param ipCaptchaThreshold      同一 IP 失败达到该次数后要求行为验证码
 * @param ipFailureWindowMinutes  IP 失败次数的统计窗口（分钟）
 * @param desktopCaptchaTypes     PC 端启用的验证码类型
 * @param mobileCaptchaTypes      移动端启用的验证码类型
 * @param passTokenTtlMinutes     通过验证码后通行令牌的有效期（分钟）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-14
 */
@Schema(title = "登录人机验证策略结果", description = "接口返回的登录人机验证策略。")
public record SysLoginCaptchaSettingVO(
    boolean enabled,
    int powMaxNumber,
    int powTtlMinutes,
    int accountCaptchaThreshold,
    int ipCaptchaThreshold,
    int ipFailureWindowMinutes,
    List<LoginCaptchaType> desktopCaptchaTypes,
    List<LoginCaptchaType> mobileCaptchaTypes,
    int passTokenTtlMinutes) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6025813947261530481L;

}
