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
import lombok.Builder;

import java.util.List;

/**
 * 一位接收人在一条消息下的全部投递，每个渠道一条
 *
 * @param receiverKey  接收人标识：内部用户为 user:&lt;ID&gt;，外部地址为摘要
 * @param userId       内部用户 ID，外部地址为空
 * @param receiverName 接收人名称
 * @param account      内部用户的账号，外部地址为空
 * @param deliveries   各渠道的投递
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
@Schema(title = "接收人投递")
public record SysMessageDeliveryReceiverVO(
    @Schema(title = "接收人标识") String receiverKey,
    @Schema(title = "内部用户 ID") Long userId,
    @Schema(title = "接收人名称") String receiverName,
    @Schema(title = "账号") String account,
    @Schema(title = "各渠道的投递") List<SysMessageDeliveryVO> deliveries) {
}
