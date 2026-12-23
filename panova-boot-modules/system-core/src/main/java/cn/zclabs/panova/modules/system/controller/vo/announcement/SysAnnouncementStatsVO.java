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

import cn.zclabs.panova.common.core.RPage;
import cn.zclabs.panova.common.enums.MessageChannel;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.time.Instant;
import java.util.List;

/**
 * 公告阅读情况：统计只计当前仍可见的有效人员，已离开范围者另列为历史记录
 *
 * @param audienceCount  当前应读人数
 * @param readCount      已读人数
 * @param receiptCount   已回执人数
 * @param overdueCount   逾期人数：截止后回执或截止后仍未回执
 * @param lockedCount    锁定公告发布时的原始接收人数，普通公告为空
 * @param historyCount   已离开范围但有阅读记录的人数
 * @param lastRemindAt   最近一次提醒时间
 * @param remindChannels 当前公告可用的提醒渠道，不能提醒时为空
 * @param readers        筛选后的分页人员明细，当前人员在前
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Builder
@Schema(title = "公告阅读情况")
public record SysAnnouncementStatsVO(
    @Schema(title = "当前应读人数") int audienceCount,
    @Schema(title = "已读人数") int readCount,
    @Schema(title = "已回执人数") int receiptCount,
    @Schema(title = "逾期人数") int overdueCount,
    @Schema(title = "原始接收人数", description = "仅锁定公告") Integer lockedCount,
    @Schema(title = "历史记录人数") int historyCount,
    @Schema(title = "最近一次提醒时间") Instant lastRemindAt,
    @Schema(title = "可用提醒渠道") List<MessageChannel> remindChannels,
    @Schema(title = "人员明细") RPage<Reader> readers) {

    /**
     * 阅读情况中的一个人
     *
     * @param userId    用户 ID
     * @param userName  用户名称
     * @param account   用户账号，已删除的用户为空
     * @param current   是否当前应读人员；false 表示已离开范围，只保留历史记录
     * @param readAt    阅读时间
     * @param receiptAt 回执时间
     * @param overdue   回执是否逾期：截止后才回执，或截止后仍未回执
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @Builder
    @Schema(name = "SysAnnouncementStatsVO.Reader", title = "公告阅读人员")
    public record Reader(
        @Schema(title = "用户 ID") Long userId,
        @Schema(title = "用户名称") String userName,
        @Schema(title = "用户账号") String account,
        @Schema(title = "是否当前应读人员") boolean current,
        @Schema(title = "阅读时间") Instant readAt,
        @Schema(title = "回执时间") Instant receiptAt,
        @Schema(title = "回执是否逾期") boolean overdue) {
    }
}
