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

import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.api.enums.LoginDevice;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * 登录身份策略，对应 {@code security.login_identity_policy} 设置组；登录页还不知道用户属于哪个租户，所以只按平台值生效
 * <p>
 * 账号密码始终开启；邮箱、手机验证码登录在开启后才出现在登录页；关闭“记住我”时登录页不显示该选项，
 * 浏览器端会话一律按未勾选处理；扫码平台开启且对应插件已启用时才出现在登录页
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
@Builder(toBuilder = true)
public record LoginIdentitySetting(
    boolean emailLoginEnabled,
    boolean phoneLoginEnabled,
    boolean rememberMeEnabled,
    @NotNull @Valid OAuthLoginSetting wecomLogin,
    @NotNull @Valid OAuthLoginSetting feishuLogin,
    @NotNull @Valid OAuthLoginSetting dingtalkLogin,
    @NotNull @Valid WeChatLoginSetting wechatLogin,
    Boolean unusualLoginAlertEnabled) {

    /**
     * 兼容尚未保存微信字段与异常登录预警开关的旧设置
     *
     * @param emailLoginEnabled        邮箱登录开关
     * @param phoneLoginEnabled        手机登录开关
     * @param rememberMeEnabled        记住我开关
     * @param wecomLogin               企业微信配置
     * @param feishuLogin              飞书配置
     * @param dingtalkLogin            钉钉配置
     * @param wechatLogin              微信配置
     * @param unusualLoginAlertEnabled 是否开启异地与新设备登录风险预警，缺省为开启
     */
    public LoginIdentitySetting {
        wechatLogin = Objects.requireNonNullElseGet(wechatLogin, WeChatLoginSetting::defaultSetting);
        unusualLoginAlertEnabled = Objects.requireNonNullElse(unusualLoginAlertEnabled, Boolean.TRUE);
    }

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "security.login_identity_policy";

    /**
     * 返回内置默认策略：只开启账号密码登录，允许浏览器端记住登录，扫码平台都不开启
     *
     * @return {@link LoginIdentitySetting} 默认登录身份策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public static LoginIdentitySetting defaultSetting() {
        return LoginIdentitySetting.builder()
            .emailLoginEnabled(false)
            .phoneLoginEnabled(false)
            .rememberMeEnabled(true)
            .wecomLogin(OAuthLoginSetting.defaultSetting())
            .feishuLogin(OAuthLoginSetting.defaultSetting())
            .dingtalkLogin(OAuthLoginSetting.defaultSetting())
            .unusualLoginAlertEnabled(true)
            .build();
    }

    /**
     * 取得扫码平台的登录配置
     *
     * @param identityType 扫码平台身份类型
     * @param loginDevice  登录端类型
     * @return {@link OAuthLoginSetting} 平台配置；不是扫码平台时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginSetting oauthLogin(IdentityType identityType, LoginDevice loginDevice) {
        return switch (identityType) {
            case WECOM -> wecomLogin;
            case FEISHU -> feishuLogin;
            case DINGTALK -> dingtalkLogin;
            case WECHAT -> switch (loginDevice) {
                case WEB -> wechatLogin.web();
                case MOBILE_APP -> wechatLogin.mobileApp();
                case MINI_PROGRAM -> wechatLogin.miniProgram();
                case null, default -> null;
            };
            case null, default -> null;
        };
    }

    /**
     * 替换三个扫码平台的配置，其他字段不变
     *
     * @param wecom    企业微信扫码登录配置
     * @param feishu   飞书扫码登录配置
     * @param dingtalk 钉钉扫码登录配置
     * @return {@link LoginIdentitySetting} 替换后的策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public LoginIdentitySetting withOAuthLogins(OAuthLoginSetting wecom, OAuthLoginSetting feishu,
                                                OAuthLoginSetting dingtalk) {
        return toBuilder()
            .wecomLogin(wecom)
            .feishuLogin(feishu)
            .dingtalkLogin(dingtalk)
            .build();
    }

    /**
     * 返回登录页可用的登录身份类型，账号始终在第一位
     *
     * @return {@link List} 已开启的登录身份类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    public List<IdentityType> enabledIdentityTypes() {
        List<IdentityType> identityTypes = new ArrayList<>(List.of(IdentityType.ACCOUNT));
        if (emailLoginEnabled) {
            identityTypes.add(IdentityType.EMAIL);
        }
        if (phoneLoginEnabled) {
            identityTypes.add(IdentityType.PHONE);
        }
        return List.copyOf(identityTypes);
    }
}
