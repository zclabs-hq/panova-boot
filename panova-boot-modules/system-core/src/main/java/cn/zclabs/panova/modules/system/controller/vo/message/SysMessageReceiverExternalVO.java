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

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 预览得到的外部接收人
 *
 * @param channel  渠道
 * @param mask     脱敏地址
 * @param name     收件人姓名
 * @param position 来源规则序号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "预览得到的外部接收人")
public record SysMessageReceiverExternalVO(
    @Schema(title = "渠道") MessageChannel channel,
    @Schema(title = "脱敏地址") String mask,
    @Schema(title = "收件人姓名") String name,
    @Schema(title = "来源规则序号") Integer position) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6624029715538019942L;

}
