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

import cn.zclabs.panova.common.util.CollectionUtils;
import cn.zclabs.panova.plugins.message.channel.api.enums.MessageContentFormat;
import lombok.Builder;
import org.jspecify.annotations.NonNull;

import java.util.List;
import java.util.Map;

/**
 * 一次投递的发送命令，内容在准备投递时保存，自动重试沿用原内容；手动重试会重新生成内容
 * <p>
 * 邮件使用主题、正文和附件；短信使用服务商模板编号、签名和参数，正文只是预览文案；
 * 企业微信、飞书和钉钉使用标题、正文及可选的格式、跳转链接和提醒目标
 *
 * @param deliveryId   投递 ID，写入服务商的追踪字段；模板测试发送时为空
 * @param address      接收地址：邮箱、手机号或即时通讯平台用户标识
 * @param receiverName 接收人名称，可为空
 * @param subject      邮件主题或即时通讯消息标题，短信为空
 * @param content      邮件 HTML 正文、短信预览文案或即时通讯文本/Markdown 正文
 * @param attachments  邮件附件和内嵌图片
 * @param templateCode 短信服务商模板编号
 * @param signName     短信签名
 * @param params       短信模板参数
 * @param format       即时通讯消息格式，为空时按纯文本或驱动默认格式发送
 * @param actionUrl    消息跳转深链接，可为空
 * @param actionLabel  跳转按钮文案，可为空
 * @param extraTargets 群机器人场景额外提醒目标（如手机号或 {@code all}）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-04
 */
@Builder
public record MessageDeliveryCommandDTO(Long deliveryId, String address, String receiverName, String subject,
                                        String content, List<Attachment> attachments, String templateCode,
                                        String signName, Map<String, String> params, MessageContentFormat format,
                                        String actionUrl, String actionLabel, List<String> extraTargets) {

    /**
     * 集合为空时使用空集合
     *
     * @param deliveryId   投递 ID
     * @param address      接收地址
     * @param receiverName 接收人名称
     * @param subject      邮件主题或消息标题
     * @param content      正文
     * @param attachments  附件
     * @param templateCode 短信模板编号
     * @param signName     短信签名
     * @param params       短信参数
     * @param format       即时通讯消息格式
     * @param actionUrl    跳转深链接
     * @param actionLabel  跳转按钮文案
     * @param extraTargets 额外提醒目标
     */
    public MessageDeliveryCommandDTO {
        attachments = CollectionUtils.copyList(attachments);
        params = CollectionUtils.copyMap(params);
        extraTargets = CollectionUtils.copyList(extraTargets);
    }

    /**
     * 不输出地址和内容，避免进入日志
     *
     * @return {@link String} 只含投递 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Override
    public @NonNull String toString() {
        return "MessageDeliveryCommandDTO[%s]".formatted(deliveryId);
    }

    /**
     * 邮件附件或正文内嵌图片；内容在发送前读入内存，大小由消息中心按系统设置限制
     *
     * @param fileName    文件名
     * @param contentType MIME 类型
     * @param content     文件内容
     * @param contentId   内嵌图片的 Content-ID，普通附件为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-04
     */
    @Builder
    public record Attachment(String fileName, String contentType, byte[] content, String contentId) {

        /**
         * 是否正文内嵌图片
         *
         * @return {@code boolean} 有 Content-ID 时为 true
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-04
         */
        public boolean inline() {
            return contentId != null;
        }

        /**
         * 不输出文件内容
         *
         * @return {@link String} 文件名和大小
         * @author payne.zhuang
         * @since 1.0.0 - 2026-04-04
         */
        @Override
        public @NonNull String toString() {
            return "Attachment[%s, %d bytes]".formatted(fileName, content == null ? 0 : content.length);
        }
    }
}
