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

import java.time.Instant;
import java.util.List;

/**
 * 我能看到的一条公告；列表不返回正文和附件，详情才返回
 *
 * @param id              公告 ID
 * @param announcementNo  公告编号
 * @param title           标题
 * @param summary         摘要
 * @param sectionCode     栏目
 * @param urgency         紧急程度
 * @param publishDeptName 发布部门
 * @param content         正文 HTML，只在详情返回
 * @param attachments     附件，只在详情返回
 * @param readRequirement 阅读要求
 * @param receiptDeadline 统一回执截止时间
 * @param displayModes    展示方式
 * @param top             当前是否置顶
 * @param platform        是否平台公告
 * @param publishedAt     发布时间
 * @param expireAt        过期时间
 * @param readAt          本人阅读时间
 * @param receiptAt       本人回执时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "我的公告")
public record SysAnnouncementBoardVO(
    @Schema(title = "公告 ID") Long id,
    @Schema(title = "公告编号") String announcementNo,
    @Schema(title = "标题") String title,
    @Schema(title = "摘要") String summary,
    @Schema(title = "栏目") String sectionCode,
    @Schema(title = "紧急程度") String urgency,
    @Schema(title = "发布部门") String publishDeptName,
    @Schema(title = "正文 HTML", description = "只在详情返回") String content,
    @Schema(title = "附件", description = "只在详情返回") List<SysAnnouncementAttachmentVO> attachments,
    @Schema(title = "阅读要求") String readRequirement,
    @Schema(title = "统一回执截止时间") Instant receiptDeadline,
    @Schema(title = "展示方式") List<String> displayModes,
    @Schema(title = "当前是否置顶") boolean top,
    @Schema(title = "是否平台公告") boolean platform,
    @Schema(title = "发布时间") Instant publishedAt,
    @Schema(title = "过期时间") Instant expireAt,
    @Schema(title = "本人阅读时间") Instant readAt,
    @Schema(title = "本人回执时间") Instant receiptAt) {
}
