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

import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Pattern;

import java.util.List;

/**
 * 提醒未读或未回执的人员
 *
 * @param channels  本次提醒的渠道
 * @param requestId 页面生成的本次提醒标识，重复提交同一次提醒不会重复发送
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "提醒未读请求")
public record SysAnnouncementRemindDTO(
    @NotEmpty(message = "{message.validation.announcement.remind-channels.required}")
    @Schema(title = "提醒渠道") List<MessageChannel> channels,
    @NotBlank(message = "{message.validation.announcement.request-id.invalid}")
    @Pattern(regexp = "[A-Za-z0-9-]{8,64}", message = "{message.validation.announcement.request-id.invalid}")
    @Schema(title = "提醒标识") String requestId) {
}
