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
 * 我的消息概况：铃铛未读数、待办数、进行中的任务数、公告弹窗和顶部横幅一次返回，收件箱或待办变化时只需查询这一个接口
 *
 * @param message      消息页签未读数
 * @param announcement 公告页签未读数
 * @param todo         当前工作区的审批待办数，引擎插件关闭时为 0
 * @param activeTasks  当前工作区等待或进行中的后台任务数，大于 0 时前端再读取任务列表
 * @param popups       需要弹出的公告，不含正文
 * @param banners      需要显示横幅的公告，不含正文
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Builder
@Schema(title = "我的消息概况")
public record SysMessageInboxSummaryVO(
    @Schema(title = "消息页签未读数") long message,
    @Schema(title = "公告页签未读数") long announcement,
    @Schema(title = "审批待办数") long todo,
    @Schema(title = "进行中的任务数") long activeTasks,
    @Schema(title = "弹窗公告", description = "未读的必读公告、未回执的回执公告，以及未读且选择弹窗的公告") List<SysAnnouncementBoardVO> popups,
    @Schema(title = "横幅公告", description = "有效期内选择横幅展示的公告") List<SysAnnouncementBoardVO> banners) {
}
