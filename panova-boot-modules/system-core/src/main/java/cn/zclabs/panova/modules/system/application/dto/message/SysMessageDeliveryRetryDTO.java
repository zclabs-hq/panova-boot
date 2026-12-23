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

package cn.zclabs.panova.modules.system.application.dto.message;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;

/**
 * 人工重试一条发送失败的投递
 *
 * @param reason 操作原因，写入操作日志，可为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Schema(title = "重试投递")
public record SysMessageDeliveryRetryDTO(
    @Size(max = 500, message = "{message.validation.delivery-reason.size}")
    @Schema(title = "操作原因") String reason) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4471028357729384613L;

}
