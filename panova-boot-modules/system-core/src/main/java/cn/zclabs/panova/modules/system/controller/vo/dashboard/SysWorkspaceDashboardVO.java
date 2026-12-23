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

package cn.zclabs.panova.modules.system.controller.vo.dashboard;

import cn.zclabs.panova.modules.system.controller.vo.tenant.SysTenantUsageVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/**
 * 租户工作区工作台系统级概览视图
 *
 * @param tenantName              当前租户名称
 * @param planName                当前租户套餐名称
 * @param expiredDate             租户到期日期，永久有效时为空
 * @param unreadMessageCount      当前用户未读站内信数量
 * @param unreadAnnouncementCount 当前用户未读公告数量
 * @param activeTaskCount         当前用户进行中的后台任务数量
 * @param quotas                  租户配额用量列表（成员数、存储空间、月度短信与邮件）
 * @param announcements           最新可见公告摘要列表
 * @param recentTasks             我发起的近期后台任务列表
 * @param recentLogins            最近登录安全记录列表
 * @param passwordSecurity        当前用户密码到期安全状态
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
@Schema(title = "租户工作台概览", description = "租户工作区首页展示的配额用量、消息公告、后台任务与登录安全概览。")
public record SysWorkspaceDashboardVO(
    @Schema(title = "租户名称") String tenantName,
    @Schema(title = "套餐名称") String planName,
    @Schema(title = "租户到期日") LocalDate expiredDate,
    @Schema(title = "未读站内信数") long unreadMessageCount,
    @Schema(title = "未读公告数") long unreadAnnouncementCount,
    @Schema(title = "进行中后台任务数") long activeTaskCount,
    @Schema(title = "租户配额用量") List<SysTenantUsageVO> quotas,
    @Schema(title = "最新可见公告") List<AnnouncementItem> announcements,
    @Schema(title = "近期后台任务") List<RecentTask> recentTasks,
    @Schema(title = "近期登录记录") List<LoginRecord> recentLogins,
    @Schema(title = "密码安全状态") SysUserContextVO.PasswordSecurity passwordSecurity) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6748392015482910384L;

    /**
     * 工作台最新公告摘要项
     *
     * @param id          公告 ID
     * @param title       公告标题
     * @param sectionCode 栏目编码
     * @param urgency     紧急程度
     * @param top         是否置顶
     * @param read        当前用户是否已读
     * @param publishedAt 发布时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysWorkspaceDashboardVO.AnnouncementItem", title = "工作台公告摘要", description = "当前用户可见的公告摘要。")
    public record AnnouncementItem(
        @Schema(title = "公告 ID") Long id,
        @Schema(title = "公告标题") String title,
        @Schema(title = "栏目编码") String sectionCode,
        @Schema(title = "紧急程度") String urgency,
        @Schema(title = "是否置顶") boolean top,
        @Schema(title = "是否已读") boolean read,
        @Schema(title = "发布时间") Instant publishedAt) implements Serializable {

        @Serial
        private static final long serialVersionUID = 2948571039482716395L;
    }

    /**
     * 工作台近期后台任务摘要项
     *
     * @param id         任务 ID
     * @param type       任务类型键
     * @param typeName   按当前语言翻译的类型名称
     * @param status     任务状态编码
     * @param total      总条目数
     * @param succeeded  成功条目数
     * @param failed     失败条目数
     * @param createdAt  创建时间
     * @param finishedAt 完成时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysWorkspaceDashboardVO.RecentTask", title = "工作台后台任务摘要", description = "当前用户发起的进行中或近期完成后台任务。")
    public record RecentTask(
        @Schema(title = "任务 ID") Long id,
        @Schema(title = "任务类型") String type,
        @Schema(title = "类型名称", description = "按当前语言翻译后的名称。") String typeName,
        @Schema(title = "任务状态") String status,
        @Schema(title = "总数") Integer total,
        @Schema(title = "成功数") Integer succeeded,
        @Schema(title = "失败数") Integer failed,
        @Schema(title = "创建时间") Instant createdAt,
        @Schema(title = "完成时间") Instant finishedAt) implements Serializable {

        @Serial
        private static final long serialVersionUID = -3847561920384756201L;
    }

    /**
     * 工作台近期登录安全记录摘要项
     *
     * @param occurredAt   登录发生时间
     * @param clientIp     来源 IP
     * @param clientRegion IP 归属地
     * @param loginDevice  登录端类型
     * @param action       登录动作
     * @param result       登录结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-06
     */
    @Builder
    @Schema(name = "SysWorkspaceDashboardVO.LoginRecord", title = "工作台登录安全记录", description = "当前用户最近的登录安全记录摘要。")
    public record LoginRecord(
        @Schema(title = "发生时间") Instant occurredAt,
        @Schema(title = "来源 IP") String clientIp,
        @Schema(title = "IP 归属地") String clientRegion,
        @Schema(title = "登录端") String loginDevice,
        @Schema(title = "动作") String action,
        @Schema(title = "结果") String result) implements Serializable {

        @Serial
        private static final long serialVersionUID = 7491028374651920384L;
    }
}
