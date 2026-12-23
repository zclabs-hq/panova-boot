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
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 修改手动预约的发送时间
 *
 * @param sendAt  新的发送时间，须晚于当前时间
 * @param version 消息乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Schema(title = "修改发送时间")
public record SysMessageRescheduleDTO(
    @NotNull(message = "{message.validation.send-at.required}")
    @Schema(title = "计划发送时间", requiredMode = Schema.RequiredMode.REQUIRED) Instant sendAt,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", requiredMode = Schema.RequiredMode.REQUIRED, example = "0") Integer version)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 8711227745935752102L;

}
