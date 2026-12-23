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

/**
 * 一条消息下某个渠道、某个状态的投递数
 *
 * @param channel 渠道
 * @param status  投递状态
 * @param count   投递数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Schema(title = "投递数")
public record SysMessageDeliveryCountVO(
    @Schema(title = "渠道") String channel,
    @Schema(title = "投递状态") String status,
    @Schema(title = "投递数") long count) {
}
