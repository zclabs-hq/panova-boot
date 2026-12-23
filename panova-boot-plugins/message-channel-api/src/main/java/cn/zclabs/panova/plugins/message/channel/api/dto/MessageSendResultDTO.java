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

package cn.zclabs.panova.plugins.message.channel.api.dto;

import cn.zclabs.panova.plugins.message.channel.api.enums.MessageSendStatus;
import org.jetbrains.annotations.PropertyKey;

import java.util.Arrays;
import java.util.List;

/**
 * 发送结果；错误只返回 i18n 键和参数，由消息中心按当前语言生成文字；参数不得包含地址、正文或密钥
 *
 * @param status            结果
 * @param providerMessageId 服务商消息 ID，受理时尽量返回
 * @param errorKey          错误的 i18n 键，受理时为空
 * @param errorArgs         错误参数，受理时为空列表
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
public record MessageSendResultDTO(MessageSendStatus status, String providerMessageId,
                                   String errorKey, List<Object> errorArgs) {

    /**
     * 服务商已受理
     *
     * @param providerMessageId 服务商消息 ID，可为空
     * @return {@link MessageSendResultDTO} 受理结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageSendResultDTO accepted(String providerMessageId) {
        return new MessageSendResultDTO(MessageSendStatus.ACCEPTED, providerMessageId, null, List.of());
    }

    /**
     * 没有成功，可以稍后重试
     *
     * @param errorKey  错误的 i18n 键
     * @param errorArgs 错误参数
     * @return {@link MessageSendResultDTO} 可重试结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageSendResultDTO retryable(@PropertyKey(resourceBundle = "i18n.messages") String errorKey, Object... errorArgs) {
        return new MessageSendResultDTO(MessageSendStatus.RETRYABLE, null, errorKey, Arrays.asList(errorArgs));
    }

    /**
     * 没有成功，重试也不会成功
     *
     * @param errorKey  错误的 i18n 键
     * @param errorArgs 错误参数
     * @return {@link MessageSendResultDTO} 失败结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    public static MessageSendResultDTO failed(@PropertyKey(resourceBundle = "i18n.messages") String errorKey, Object... errorArgs) {
        return new MessageSendResultDTO(MessageSendStatus.FAILED, null, errorKey, Arrays.asList(errorArgs));
    }
}
