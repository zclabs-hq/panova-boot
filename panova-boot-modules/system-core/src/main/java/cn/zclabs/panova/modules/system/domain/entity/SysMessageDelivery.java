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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.enums.MessageDeliveryStatus;
import cn.zclabs.panova.modules.system.api.enums.MessageSourceType;
import cn.zclabs.panova.modules.system.domain.enums.MessageReceiverType;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageDeliveryPayload;
import lombok.Getter;
import lombok.Setter;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 投递：一个接收人在一个渠道上的一次发送
 * <p>
 * 准备成功后固定接收人、语言、内容和渠道账号，后续修改模板或规则不影响已准备的投递
 * 不使用逻辑删除和乐观锁，发送结果只在状态仍为 SENDING 时写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
public class SysMessageDelivery implements Serializable {

    @Serial
    private static final long serialVersionUID = 6352087914316023759L;

    /**
     * 主键 ID
     */
    private Long id;

    /**
     * 所属租户，与消息一致
     */
    private Long tenantId;

    /**
     * 所属消息
     */
    private Long messageId;

    /**
     * 冗余的消息来源
     */
    private MessageSourceType sourceType;

    /**
     * 渠道
     */
    private MessageChannel channel;

    /**
     * 接收人类型
     */
    private MessageReceiverType receiverType;

    /**
     * 内部用户 ID
     */
    private Long userId;

    /**
     * 接收人名称
     */
    private String receiverName;

    /**
     * 去重键：内部用户为 {@code user:<ID>}，外部地址为渠道加规范化地址
     */
    private String receiverKey;

    /**
     * 接收地址密文，站内信为空
     */
    private String addressCipher;

    /**
     * 地址脱敏值
     */
    private String addressMask;

    /**
     * 渲染语言
     */
    private String locale;

    /**
     * 标题或邮件主题
     */
    private String title;

    /**
     * 正文
     */
    private String content;

    /**
     * 纯文本摘要
     */
    private String summary;

    /**
     * 固定的渠道账号
     */
    private String channelCode;

    /**
     * 邮件和短信的发送参数快照
     */
    private MessageDeliveryPayload payloadSnapshot;

    /**
     * 状态
     */
    private MessageDeliveryStatus status;

    /**
     * 已尝试次数
     */
    private Integer attemptCount;

    /**
     * 下次尝试时间
     */
    private Instant nextAttemptAt;

    /**
     * 服务商消息 ID
     */
    private String providerMessageId;

    /**
     * 站内信写入时间，或渠道受理时间
     */
    private Instant sentAt;

    /**
     * 错误摘要
     */
    private String lastError;

    /**
     * 已读时间，仅站内行
     */
    private Instant readAt;

    /**
     * 回执时间，仅公告站内行
     */
    private Instant receiptAt;

    /**
     * 创建时间
     */
    private Instant createdAt;

    /**
     * 更新时间
     */
    private Instant updatedAt;

    /**
     * 为消息的一个渠道创建投递，归属和来源与消息一致
     *
     * @param message 所属消息
     * @param channel 渠道
     * @return {@link SysMessageDelivery} 未准备的投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static SysMessageDelivery of(SysMessage message, MessageChannel channel) {
        return of(message.getTenantId(), message.getId(), message.getSourceType(), channel);
    }

    /**
     * 为已保存的消息创建投递，只知道消息 ID 时使用
     *
     * @param tenantId   消息所属工作区
     * @param messageId  消息 ID
     * @param sourceType 消息来源
     * @param channel    渠道
     * @return {@link SysMessageDelivery} 未准备的投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static SysMessageDelivery of(Long tenantId, Long messageId, MessageSourceType sourceType,
                                        MessageChannel channel) {
        SysMessageDelivery delivery = new SysMessageDelivery();
        delivery.setTenantId(tenantId);
        delivery.setMessageId(messageId);
        delivery.setSourceType(sourceType);
        delivery.setChannel(channel);
        delivery.setAttemptCount(0);
        return delivery;
    }

    /**
     * 内部用户的去重键
     *
     * @param userId 用户 ID
     * @return {@link String} 去重键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public static String userKey(Long userId) {
        return "user:%d".formatted(userId);
    }

    /**
     * 站内信在准备事务中直接写入收件箱，提交后即可在“我的消息”中看到
     *
     * @param now 准备时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void deliverInApp(Instant now) {
        this.sentAt = now;
        this.status = MessageDeliveryStatus.SUCCEEDED;
    }

    /**
     * 进入发送队列，到点后由后台发送；准备完成和达到账号限速时都走这里，不计入尝试次数
     *
     * @param sendAt 最早发送时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void queue(Instant sendAt) {
        this.nextAttemptAt = sendAt;
        this.status = MessageDeliveryStatus.PENDING;
    }

    /**
     * 渠道已受理
     *
     * @param providerMessageId 服务商消息 ID
     * @param now               受理时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void accept(String providerMessageId, Instant now) {
        this.attemptCount++;
        this.providerMessageId = providerMessageId;
        this.sentAt = now;
        this.nextAttemptAt = null;
        this.lastError = null;
        this.status = MessageDeliveryStatus.SUCCEEDED;
    }

    /**
     * 一次发送没有成功，计入尝试次数；给了重试时间时放回队列，否则记为失败
     *
     * @param error   失败原因
     * @param retryAt 下次尝试时间，不再重试时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void failAttempt(String error, Instant retryAt) {
        this.attemptCount++;
        this.lastError = StringUtils.abbreviate(error, SysMessage.ERROR_MAX);
        this.nextAttemptAt = retryAt;
        this.status = retryAt == null ? MessageDeliveryStatus.FAILED : MessageDeliveryStatus.PENDING;
    }

    /**
     * 还没调用渠道就失败，例如模板出错、账号停用或附件不可用，不影响其他投递；修复后可以手动重试
     *
     * @param error 失败原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void fail(String error) {
        this.status = MessageDeliveryStatus.FAILED;
        this.nextAttemptAt = null;
        this.lastError = StringUtils.abbreviate(error, SysMessage.ERROR_MAX);
    }

    /**
     * 不发送，例如接收人没有邮箱或渠道已关闭
     *
     * @param reason 跳过原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void skip(String reason) {
        this.status = MessageDeliveryStatus.SKIPPED;
        this.nextAttemptAt = null;
        this.lastError = StringUtils.abbreviate(reason, SysMessage.ERROR_MAX);
    }
}
