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

import cn.zclabs.panova.common.exception.BizException;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;

/**
 * 驱动读取的平台应用凭据，各平台共用同一组字段，空白值视为未填写；格式错误统一转为可展示的业务异常
 * <p>
 * 企业微信的 AppID 是企业 ID，AgentId 只有企业微信使用；飞书、钉钉的 AppID 分别是 App ID 和 Client ID
 *
 * @param appId       应用标识
 * @param agentId     企业微信应用的 AgentId，其他平台为空
 * @param appSecret   已解密的应用密钥
 * @param loginDevice 已规范化的登录端协议值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public record OAuthLoginConfigDTO(String appId, String agentId, String appSecret, String loginDevice) {

    /**
     * 应用标识的配置键，配置错误提示据此换成各平台的字段名
     */
    public static final String APP_ID = "appId";

    /**
     * 企业微信应用 AgentId 的配置键
     */
    public static final String AGENT_ID = "agentId";

    /**
     * 应用密钥的配置键
     */
    public static final String APP_SECRET = "appSecret";

    /**
     * 读取必填的应用标识
     *
     * @return {@link String} 去掉首尾空白的应用标识
     * @throws BizException 未填写时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public String requiredAppId() {
        return required(appId, APP_ID);
    }

    /**
     * 读取必填的 AgentId
     *
     * @return {@link String} 去掉首尾空白的 AgentId
     * @throws BizException 未填写时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public String requiredAgentId() {
        return required(agentId, AGENT_ID);
    }

    /**
     * 读取必填的应用密钥
     *
     * @return {@link String} 去掉首尾空白的应用密钥
     * @throws BizException 未填写时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public String requiredAppSecret() {
        return required(appSecret, APP_SECRET);
    }

    /**
     * 配置项未填写时的业务异常
     *
     * @param key 配置键
     * @return {@link BizException} 提示填写该项
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public static BizException missing(String key) {
        return BizException.i18n("common.field.required", key);
    }

    /**
     * 配置项格式不正确时的业务异常
     *
     * @param key 配置键
     * @return {@link BizException} 提示该项的值不正确
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public static BizException invalid(String key) {
        return BizException.i18n("common.field.invalid", key);
    }

    /**
     * 只输出应用标识，避免密钥出现在日志中
     *
     * @return {@link String} 不含密钥的描述
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    @Override
    public @NonNull String toString() {
        return "OAuthLoginConfigDTO[appId=%s, agentId=%s]".formatted(appId, agentId);
    }

    /**
     * 读取必填项，空白视为未填写
     *
     * @param value 配置值
     * @param key   配置键
     * @return {@link String} 去掉首尾空白的值
     * @throws BizException 未填写时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    private static String required(String value, String key) {
        String trimmed = StringUtils.trimToNull(value);
        if (trimmed == null) {
            throw missing(key);
        }
        return trimmed;
    }
}
