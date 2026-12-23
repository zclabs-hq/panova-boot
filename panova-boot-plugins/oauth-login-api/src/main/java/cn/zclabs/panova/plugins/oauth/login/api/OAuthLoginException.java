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

import java.io.Serial;

/**
 * 调用扫码登录平台失败，如网络错误、平台返回错误码或返回内容缺少必需字段
 * <p>
 * 异常信息写明平台接口和错误码，供管理员排查；不得包含密钥、令牌和授权码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-28
 */
public class OAuthLoginException extends RuntimeException {

    @Serial
    private static final long serialVersionUID = 5902913113686173887L;

    /**
     * 平台返回错误或内容不完整
     *
     * @param message 错误说明
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginException(String message) {
        super(message);
    }

    /**
     * 网络或解析错误
     *
     * @param message 错误说明
     * @param cause   原始异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-28
     */
    public OAuthLoginException(String message, Throwable cause) {
        super(message, cause);
    }
}
