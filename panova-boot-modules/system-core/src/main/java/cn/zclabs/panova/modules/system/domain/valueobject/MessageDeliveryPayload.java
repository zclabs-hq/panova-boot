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

package cn.zclabs.panova.modules.system.domain.valueobject;

import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageContentFormat;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * 邮件、短信与即时通讯投递准备时固定下来的发送参数，发送和重试都按它组装请求
 *
 * @param attachmentFileIds 邮件附件文件 ID
 * @param logoFileId        邮件 Logo 文件 ID，没有 Logo 时为空
 * @param logoTenantId      Logo 文件所属租户，平台文件为空
 * @param templateCode      短信服务商模板编号
 * @param signName          短信签名
 * @param params            短信模板参数
 * @param format            即时通讯消息格式，为空时按驱动默认格式处理
 * @param actionUrl         即时通讯消息跳转链接，可为空
 * @param actionLabel       即时通讯消息跳转按钮文案，可为空
 * @param extraTargets      群机器人场景额外提醒目标（如手机号或 {@code all}）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
public record MessageDeliveryPayload(List<Long> attachmentFileIds, Long logoFileId, Long logoTenantId,
                                     String templateCode, String signName,
                                     Map<String, String> params, MessageContentFormat format,
                                     String actionUrl, String actionLabel,
                                     List<String> extraTargets) implements Serializable {

    @Serial
    private static final long serialVersionUID = 9009513106361680480L;

    /**
     * 没有快照的投递使用的空参数
     */
    public static final MessageDeliveryPayload EMPTY = MessageDeliveryPayload.builder().build();

    /**
     * 列表和参数未填写时用空集合；短信参数值可能为空，{@link Map#copyOf} 不接受空值，所以复制为 {@link LinkedHashMap}
     *
     * @param attachmentFileIds 邮件附件文件 ID
     * @param logoFileId        邮件 Logo 文件 ID
     * @param logoTenantId      Logo 文件所属租户
     * @param templateCode      短信服务商模板编号
     * @param signName          短信签名
     * @param params            短信模板参数
     * @param format            即时通讯消息格式
     * @param actionUrl         跳转链接
     * @param actionLabel       跳转按钮文案
     * @param extraTargets      额外提醒目标
     */
    public MessageDeliveryPayload {
        attachmentFileIds = CollectionUtils.copyList(attachmentFileIds);
        params = params == null ? Map.of() : new LinkedHashMap<>(params);
        extraTargets = CollectionUtils.copyList(extraTargets);
    }

    /**
     * 邮件发送参数
     *
     * @param attachmentFileIds 附件文件 ID
     * @param logoFileId        Logo 文件 ID，可为空
     * @param logoTenantId      Logo 文件所属租户
     * @return {@link MessageDeliveryPayload} 发送参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static MessageDeliveryPayload email(List<Long> attachmentFileIds, Long logoFileId, Long logoTenantId) {
        return MessageDeliveryPayload.builder()
            .attachmentFileIds(attachmentFileIds)
            .logoFileId(logoFileId)
            .logoTenantId(logoTenantId)
            .build();
    }

    /**
     * 短信发送参数
     *
     * @param templateCode 服务商模板编号
     * @param signName     签名
     * @param params       模板参数
     * @return {@link MessageDeliveryPayload} 发送参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static MessageDeliveryPayload sms(String templateCode, String signName, Map<String, String> params) {
        return MessageDeliveryPayload.builder().templateCode(templateCode).signName(signName).params(params).build();
    }

    /**
     * 即时通讯消息发送参数
     *
     * @param format       消息格式
     * @param actionUrl    跳转深链接，可为空
     * @param actionLabel  跳转按钮文案，可为空
     * @param extraTargets 群机器人额外提醒目标
     * @return {@link MessageDeliveryPayload} 发送参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    public static MessageDeliveryPayload im(MessageContentFormat format, String actionUrl, String actionLabel,
                                            List<String> extraTargets) {
        return MessageDeliveryPayload.builder()
            .format(format)
            .actionUrl(actionUrl)
            .actionLabel(actionLabel)
            .extraTargets(extraTargets)
            .build();
    }
}
