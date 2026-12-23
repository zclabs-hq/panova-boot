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

package cn.zclabs.panova.modules.system.application.dto.announcement;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * 撤回公告
 *
 * @param reason  撤回原因
 * @param version 版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "撤回公告请求")
public record SysAnnouncementWithdrawDTO(
    @NotBlank(message = "{message.validation.announcement.withdraw-reason.required}")
    @Size(max = 500, message = "{message.validation.announcement.withdraw-reason.size}")
    @Schema(title = "撤回原因") String reason,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", example = "0") Integer version) {
}
