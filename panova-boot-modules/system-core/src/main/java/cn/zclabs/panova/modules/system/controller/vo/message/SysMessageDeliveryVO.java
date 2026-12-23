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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 一条消息的投递明细；地址只返回脱敏值
 *
 * @param id                投递 ID
 * @param channel           渠道
 * @param userId            内部用户 ID
 * @param receiverName      接收人名称
 * @param addressMask       地址脱敏值
 * @param locale            渲染语言
 * @param title             标题或邮件主题
 * @param summary           纯文本摘要
 * @param channelCode       渠道账号
 * @param status            状态
 * @param attemptCount      已尝试次数
 * @param nextAttemptAt     下次发送时间
 * @param sentAt            站内信写入时间或渠道受理时间
 * @param providerMessageId 服务商消息 ID
 * @param lastError         错误或跳过原因
 * @param readAt            已读时间
 * @param createdAt         创建时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Schema(title = "投递明细")
public record SysMessageDeliveryVO(
    @Schema(title = "投递 ID") Long id,
    @Schema(title = "渠道", example = "IN_APP") String channel,
    @Schema(title = "内部用户 ID") Long userId,
    @Schema(title = "接收人名称") String receiverName,
    @Schema(title = "地址脱敏值") String addressMask,
    @Schema(title = "渲染语言", example = "zh-CN") String locale,
    @Schema(title = "标题") String title,
    @Schema(title = "摘要") String summary,
    @Schema(title = "渠道账号") String channelCode,
    @Schema(title = "状态", example = "SUCCEEDED") String status,
    @Schema(title = "已尝试次数") Integer attemptCount,
    @Schema(title = "下次发送时间") Instant nextAttemptAt,
    @Schema(title = "写入或受理时间") Instant sentAt,
    @Schema(title = "服务商消息 ID") String providerMessageId,
    @Schema(title = "错误或跳过原因") String lastError,
    @Schema(title = "已读时间") Instant readAt,
    @Schema(title = "创建时间") Instant createdAt)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 3092746158830271945L;
}
