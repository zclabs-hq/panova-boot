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

import jakarta.validation.constraints.Size;
import org.apache.commons.lang3.StringUtils;

import java.net.URI;
import java.net.URISyntaxException;

/**
 * 一个扫码平台的登录配置，作为登录身份策略的字段保存
 * <p>
 * 各平台共用同一组字段，企业微信用 {@code agentId}，飞书和钉钉不用；应用密钥保存密文，设置页只返回掩码
 *
 * @param enabled     是否在登录页显示该平台
 * @param redirectUri 平台授权后跳回的前端回调地址，须与平台后台登记的一致
 * @param appId       应用标识，企业微信为 CorpID，飞书为 App ID，钉钉为 Client ID
 * @param agentId     企业微信应用的 AgentId，其他平台为空
 * @param appSecret   应用密钥的密文
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public record OAuthLoginSetting(
    boolean enabled,
    @Size(max = 500) String redirectUri,
    @Size(max = 128) String appId,
    @Size(max = 64) String agentId,
    @Size(max = 1000) String appSecret) {

    /**
     * 前端回调页的路径前缀，完整路径以插件标识结尾
     */
    public static final String CALLBACK_PATH = "/auth/callback/";

    /**
     * 去掉各字段首尾空白，空串按未填写处理
     *
     * @param enabled     是否在登录页显示该平台
     * @param redirectUri 前端回调地址
     * @param appId       应用标识
     * @param agentId     企业微信应用的 AgentId
     * @param appSecret   应用密钥
     */
    public OAuthLoginSetting {
        redirectUri = StringUtils.trimToNull(redirectUri);
        appId = StringUtils.trimToNull(appId);
        agentId = StringUtils.trimToNull(agentId);
        appSecret = StringUtils.trimToNull(appSecret);
    }

    /**
     * 未开启、未填写的默认配置
     *
     * @return {@link OAuthLoginSetting} 默认配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public static OAuthLoginSetting defaultSetting() {
        return new OAuthLoginSetting(false, null, null, null, null);
    }

    /**
     * 替换应用密钥，其他字段不变
     *
     * @param secret 新的应用密钥
     * @return {@link OAuthLoginSetting} 替换后的配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginSetting withAppSecret(String secret) {
        return new OAuthLoginSetting(enabled, redirectUri, appId, agentId, secret);
    }

    /**
     * 回调地址是否指向本平台的前端回调页：带主机名的 http 或 https 地址，不带用户信息、查询参数和片段，
     * 路径以 {@code /auth/callback/{provider}} 结尾
     *
     * @param provider 插件标识
     * @return {@code boolean} 符合要求时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public boolean redirectUriMatches(String provider) {
        if (redirectUri == null) {
            return false;
        }
        try {
            URI uri = new URI(redirectUri);
            String scheme = uri.getScheme();
            return ("https".equalsIgnoreCase(scheme) || "http".equalsIgnoreCase(scheme))
                && StringUtils.isNotBlank(uri.getHost()) && uri.getRawUserInfo() == null
                && uri.getRawQuery() == null && uri.getRawFragment() == null
                && uri.getPath() != null && uri.getPath().endsWith(CALLBACK_PATH + provider);
        } catch (URISyntaxException ex) {
            return false;
        }
    }
}
