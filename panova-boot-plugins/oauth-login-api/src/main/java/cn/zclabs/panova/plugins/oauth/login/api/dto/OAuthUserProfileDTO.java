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

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * 扫码确认后得到的平台账号
 *
 * @param subject     平台内稳定的账号标识，写入登录身份的标识，如企业微信 userid、飞书 union_id、钉钉 unionId
 * @param displayName 平台账号昵称，供绑定确认和个人中心展示；平台没有返回时为空
 * @param extra       平台附加标识，如 open_id、tenant_key，只用于展示和排查；值为空的项不保留
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public record OAuthUserProfileDTO(String subject, String displayName, Map<String, String> extra) {

    /**
     * 账号标识必须存在；附加标识去掉空值后复制，平台未返回的字段不写入
     *
     * @param subject     账号标识
     * @param displayName 昵称
     * @param extra       附加标识
     */
    public OAuthUserProfileDTO {
        Objects.requireNonNull(subject, "subject");
        Map<String, String> copied = new LinkedHashMap<>();
        if (extra != null) {
            extra.forEach((key, value) -> {
                if (value == null) {
                    return;
                }

                copied.put(key, value);
            });
        }
        extra = Collections.unmodifiableMap(copied);
    }
}
