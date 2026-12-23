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

package cn.zclabs.panova.plugins.message.channel.api.enums;

/**
 * 一次发送请求的结果，由消息中心决定后续是否重试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public enum MessageSendStatus {

    /**
     * 服务商明确受理；不代表接收人已经收到
     */
    ACCEPTED,

    /**
     * 没有成功，但稍后可能成功，例如连接失败、超时、被限流
     */
    RETRYABLE,

    /**
     * 没有成功，重试也不会成功，例如地址被拒、模板不存在、认证失败
     */
    FAILED
}
