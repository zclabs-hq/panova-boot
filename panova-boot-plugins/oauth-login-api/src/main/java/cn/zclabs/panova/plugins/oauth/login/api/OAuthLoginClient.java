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

package cn.zclabs.panova.plugins.oauth.login.api;

import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthAuthorizationDTO;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthUserProfileDTO;

/**
 * 一份平台配置的客户端，由驱动按配置创建，多个请求线程共用
 * <p>
 * 调用平台失败时抛出 {@link OAuthLoginException}，异常信息只给管理员排查，不得包含密钥、令牌和授权码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
public interface OAuthLoginClient {

    /**
     * 生成平台授权页地址；前端嵌入二维码时从这个地址读取所需参数，嵌入失败时直接跳转过去
     *
     * @param state       一次性 state，平台回调时原样带回
     * @param redirectUri 平台后台登记的回调地址
     * @return {@link OAuthAuthorizationDTO} 网站或 SDK 授权参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    OAuthAuthorizationDTO authorize(String state, String redirectUri);

    /**
     * 用授权码换取平台账号；授权码只能使用一次，失败后不重试
     *
     * @param code        平台回调带回的授权码
     * @param redirectUri 生成授权页地址时使用的回调地址，部分平台换取令牌时要求一致
     * @return {@link OAuthUserProfileDTO} 平台账号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-29
     */
    OAuthUserProfileDTO exchange(String code, String redirectUri);
}
