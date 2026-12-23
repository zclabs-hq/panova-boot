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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.core.PluginDriver;
import cn.zclabs.panova.plugins.oauth.login.api.dto.OAuthLoginConfigDTO;
import org.apache.commons.lang3.StringUtils;

/**
 * 扫码登录平台驱动，按平台配置创建客户端
 * <p>
 * 驱动只负责与平台交互，生成授权页地址、用授权码换平台账号；state、身份查询、绑定和登录由系统模块完成
 * 平台标识的大写形式必须对应一个扫码登录的身份类型，对应不上的驱动不会被使用
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public interface OAuthLoginDriver extends PluginDriver {

    /**
     * 平台标识
     *
     * @return {@link String} 如 wecom、feishu、dingtalk，也是前端回调地址中的平台段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    @Override
    String provider();

    /**
     * 完整插件标识，提供方标识为空白时返回空串
     *
     * @return {@link String} 如 oauth-login-wecom、oauth-login-feishu
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    @Override
    default String pluginId() {
        String provider = provider();
        return StringUtils.isBlank(provider) ? Chars.EMPTY : "oauth-login-" + provider;
    }

    /**
     * 按配置创建客户端；只校验配置格式，不访问平台
     *
     * @param config 已解密的完整配置
     * @return {@link OAuthLoginClient} 客户端
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    OAuthLoginClient create(OAuthLoginConfigDTO config);
}
