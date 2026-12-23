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
 * 一条消息的投递统计：接收人数，以及按渠道和状态的投递数
 *
 * @param receivers 接收人数
 * @param counts    按渠道和状态的投递数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
@Schema(title = "投递统计")
public record SysMessageDeliveryStatsVO(
    @Schema(title = "接收人数") long receivers,
    @Schema(title = "按渠道和状态的投递数") List<SysMessageDeliveryCountVO> counts) {
}
