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

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 登录身份策略结果：返回邮箱、手机验证码登录和“记住我”的开关，以及各扫码平台的登录配置
 *
 * @param emailLoginEnabled        是否开启邮箱验证码登录
 * @param phoneLoginEnabled        是否开启手机短信验证码登录
 * @param rememberMeEnabled        是否允许浏览器端勾选“记住我”
 * @param wecomLogin               企业微信扫码登录配置
 * @param feishuLogin              飞书扫码登录配置
 * @param dingtalkLogin            钉钉扫码登录配置
 * @param wechatLogin              微信各端应用配置
 * @param unusualLoginAlertEnabled 是否开启异地与新设备登录风险预警
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Schema(title = "登录身份策略结果", description = "接口返回的登录身份策略。")
public record SysLoginIdentitySettingVO(
    boolean emailLoginEnabled,
    boolean phoneLoginEnabled,
    boolean rememberMeEnabled,
    OAuthLogin wecomLogin,
    OAuthLogin feishuLogin,
    OAuthLogin dingtalkLogin,
    WeChatLogin wechatLogin,
    Boolean unusualLoginAlertEnabled) implements Serializable {

    @Serial
    private static final long serialVersionUID = 3696010556992263488L;

    /**
     * 扫码平台登录配置结果；应用密钥只返回掩码，未保存过时为空
     *
     * @param enabled     是否在登录页显示该平台
     * @param redirectUri 前端回调地址
     * @param appId       应用标识
     * @param agentId     企业微信应用的 AgentId
     * @param appSecret   应用密钥掩码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    @Schema(name = "SysLoginIdentitySettingVO.OAuthLogin", title = "扫码平台登录配置结果", description = "接口返回的一个扫码平台的登录配置，应用密钥只返回掩码。")
    public record OAuthLogin(
        boolean enabled,
        String redirectUri,
        String appId,
        String agentId,
        String appSecret) implements Serializable {

        @Serial
        private static final long serialVersionUID = -762280112672269438L;

    }

    /**
     * 微信各端的配置结果，密钥由已有 OAuth 转换方法掩码
     *
     * @param web         网站应用
     * @param mobileApp   移动应用
     * @param miniProgram 小程序
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public record WeChatLogin(OAuthLogin web, OAuthLogin mobileApp, OAuthLogin miniProgram) implements Serializable {
    }

}
