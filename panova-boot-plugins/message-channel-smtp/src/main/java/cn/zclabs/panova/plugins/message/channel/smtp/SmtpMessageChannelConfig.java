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

package cn.zclabs.panova.plugins.message.channel.smtp;

import lombok.Builder;
import org.jspecify.annotations.NonNull;

/**
 * 已校验的 SMTP 连接配置
 *
 * @param host                  服务器地址
 * @param port                  端口
 * @param security              加密方式：SSL、STARTTLS 或 NONE
 * @param username              登录账号，匿名服务器为空
 * @param password              登录密码
 * @param fromAddress           发件人邮箱
 * @param fromName              发件人名称
 * @param connectTimeoutSeconds 连接超时秒数
 * @param readTimeoutSeconds    读写超时秒数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Builder
record SmtpMessageChannelConfig(String host, int port, String security, String username, String password,
                                String fromAddress,
                                String fromName, int connectTimeoutSeconds, int readTimeoutSeconds) {

    /**
     * 不输出密码
     *
     * @return {@link String} 服务器和端口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    public @NonNull String toString() {
        return "SmtpMessageChannelConfig[%s:%d %s]".formatted(host, port, security);
    }
}
