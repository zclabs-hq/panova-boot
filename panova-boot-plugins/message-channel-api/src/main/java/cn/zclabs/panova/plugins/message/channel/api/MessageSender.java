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

package cn.zclabs.panova.plugins.message.channel.api;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageDeliveryCommandDTO;
import cn.zclabs.panova.plugins.message.channel.api.dto.MessageSendResultDTO;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;

/**
 * 一个渠道账号的发送器，由驱动按账号配置创建，多个发送线程共用
 * <p>
 * 实现不得让 SDK 或 HTTP 客户端自行重发，重试由消息中心统一安排
 * 超时、断连等稍后可能成功的错误返回 RETRYABLE，地址被拒、认证失败等重试也不会成功的错误返回 FAILED
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-05
 */
public interface MessageSender extends AutoCloseable {

    /**
     * 错误原因的最大长度
     */
    int REASON_MAX = 200;

    /**
     * 发送一次；不抛出异常，所有错误都转成结果
     *
     * @param command 投递命令
     * @return {@link MessageSendResultDTO} 发送结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    MessageSendResultDTO send(MessageDeliveryCommandDTO command);

    /**
     * 测试账号能否连通和认证，不发送任何消息
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    void check();

    /**
     * 释放连接等资源；默认没有需要释放的资源
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    @Override
    default void close() {
        // 默认没有需要释放的资源
    }

    /**
     * 取异常的根本原因并压成一行，供管理员排查；调用方保证异常信息里没有密钥
     *
     * @param ex 异常
     * @return {@link String} 截断后的原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-05
     */
    static String reason(Throwable ex) {
        Throwable root = ExceptionUtils.getRootCause(ex);
        String message = StringUtils.defaultIfBlank(root.getMessage(), root.getClass().getSimpleName());
        return StringUtils.abbreviate(message.replaceAll("\\s+", Chars.SPACE).trim(), REASON_MAX);
    }
}
