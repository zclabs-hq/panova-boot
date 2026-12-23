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

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;

import java.util.Objects;

/**
 * 微信三端的应用配置，复用 OAuth 凭据和密钥处理，App 和小程序不使用回调地址和 AgentId
 *
 * @param web         网站应用配置
 * @param mobileApp   移动应用配置
 * @param miniProgram 小程序配置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public record WeChatLoginSetting(@NotNull @Valid OAuthLoginSetting web,
                                 @NotNull @Valid OAuthLoginSetting mobileApp,
                                 @NotNull @Valid OAuthLoginSetting miniProgram) {

    /**
     * 旧设置缺少微信配置时按关闭处理
     *
     * @param web         网站应用配置
     * @param mobileApp   移动应用配置
     * @param miniProgram 小程序配置
     */
    public WeChatLoginSetting {
        web = Objects.requireNonNullElseGet(web, OAuthLoginSetting::defaultSetting);
        mobileApp = Objects.requireNonNullElseGet(mobileApp, OAuthLoginSetting::defaultSetting);
        miniProgram = Objects.requireNonNullElseGet(miniProgram, OAuthLoginSetting::defaultSetting);
    }

    /**
     * 三端均未启用的默认配置
     *
     * @return {@link WeChatLoginSetting} 默认配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public static WeChatLoginSetting defaultSetting() {
        return new WeChatLoginSetting(null, null, null);
    }
}
