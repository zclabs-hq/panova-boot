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

import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementBoardVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 铃铛弹层的最近通知：最近的站内信和公告一次返回
 *
 * @param messages      最近的站内信，不含正文
 * @param announcements 最近的公告，置顶在前，不含正文
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
@Schema(title = "我的最近通知")
public record SysMessageInboxFeedVO(
    @Schema(title = "最近的站内信") List<SysMessageInboxVO> messages,
    @Schema(title = "最近的公告") List<SysAnnouncementBoardVO> announcements) {
}
