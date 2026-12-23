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

package cn.zclabs.panova.modules.system.controller.vo.announcement;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.util.List;

/**
 * 页面外框需要的公告提醒：未读数、要弹出的公告和顶部横幅，由同一次可见范围计算得出
 *
 * @param unread  未读公告数
 * @param popups  需要弹出的公告，不含正文
 * @param banners 需要显示横幅的公告，不含正文
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Builder
@Schema(title = "公告提醒")
public record SysAnnouncementNoticeVO(
    @Schema(title = "未读公告数") long unread,
    @Schema(title = "弹窗公告", description = "未读的必读公告、未回执的回执公告，以及未读且选择弹窗的公告") List<SysAnnouncementBoardVO> popups,
    @Schema(title = "横幅公告", description = "有效期内选择横幅展示的公告") List<SysAnnouncementBoardVO> banners) {
}
