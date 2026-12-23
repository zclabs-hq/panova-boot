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

package cn.zclabs.panova.plugins.oauth.login.api.dto;

/**
 * 授权页地址或移动 SDK 所需参数
 *
 * @param authorizeUrl 网站授权地址，移动应用为空
 * @param appId        移动应用 AppID，网站可为空
 * @param scope        移动应用授权范围，网站可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public record OAuthAuthorizationDTO(String authorizeUrl, String appId, String scope) {
}
