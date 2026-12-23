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
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.modules.system.api.enums.*;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

/**
 * 新建或修改公告；已发布公告只能修改内容类字段，发布范围、锁定接收人、阅读要求和回执截止在发布后固定
 *
 * @param title             标题
 * @param summary           摘要
 * @param sectionCode       栏目
 * @param urgency           紧急程度
 * @param publishDeptId     发布部门 ID，手工填写时为空
 * @param publishDeptName   发布部门名称
 * @param content           正文 HTML，保存时按白名单清洗
 * @param attachmentFileIds 附件文件 ID
 * @param receiverScope     发布范围
 * @param lockReceiverFlag  是否锁定接收人，为空按否处理
 * @param targetTenantMode  平台公告的投放租户
 * @param targetTenantIds   平台公告指定投放的租户
 * @param targetMemberType  平台公告在租户中面向的人员
 * @param readRequirement   阅读要求
 * @param receiptDeadline   统一回执截止时间
 * @param displayModes      展示方式
 * @param topFlag           是否置顶，为空按否处理
 * @param topUntil          置顶到期时间
 * @param notifyChannels    发布提醒渠道
 * @param scheduledAt       定时发布时间，为空表示立即发布
 * @param expireAt          过期时间，为空表示长期有效
 * @param version           修改时的版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "保存公告请求")
public record SysAnnouncementSaveDTO(
    @NotBlank(message = "{message.validation.announcement.title.required}")
    @Size(max = 200, message = "{message.validation.announcement.title.size}")
    @Schema(title = "标题") String title,
    @Size(max = 500, message = "{message.validation.announcement.summary.size}")
    @Schema(title = "摘要") String summary,
    @Size(max = 64, message = "{message.validation.announcement.section.size}")
    @Schema(title = "栏目", description = "字典 announcement_section") String sectionCode,
    @NotNull(message = "{message.validation.announcement.urgency.required}")
    @Schema(title = "紧急程度", example = "NORMAL") MessagePriority urgency,
    @Schema(title = "发布部门 ID") Long publishDeptId,
    @Size(max = 100, message = "{message.validation.announcement.dept.size}")
    @Schema(title = "发布部门名称") String publishDeptName,
    @NotBlank(message = "{message.validation.announcement.content.required}")
    @Schema(title = "正文 HTML") String content,
    @Schema(title = "附件文件 ID") List<Long> attachmentFileIds,
    @Schema(title = "发布范围") List<@Valid @NotNull(message = "{message.validation.rule.required}") Scope> receiverScope,
    @Schema(title = "锁定接收人", example = "false") Boolean lockReceiverFlag,
    @Schema(title = "投放租户", description = "仅平台公告") AnnouncementTargetTenantMode targetTenantMode,
    @Schema(title = "指定投放的租户", description = "仅平台公告") List<Long> targetTenantIds,
    @Schema(title = "面向人员", description = "仅平台公告") AnnouncementTargetMemberType targetMemberType,
    @NotNull(message = "{message.validation.announcement.read-requirement.required}")
    @Schema(title = "阅读要求", example = "NONE") AnnouncementReadRequirement readRequirement,
    @Schema(title = "统一回执截止时间") Instant receiptDeadline,
    @Schema(title = "展示方式") List<AnnouncementDisplayMode> displayModes,
    @Schema(title = "置顶", example = "false") Boolean topFlag,
    @Schema(title = "置顶到期时间") Instant topUntil,
    @Schema(title = "发布提醒渠道") List<MessageChannel> notifyChannels,
    @Schema(title = "定时发布时间") Instant scheduledAt,
    @Schema(title = "过期时间") Instant expireAt,
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号") Integer version) {

    /**
     * 公告发布范围中的一条规则，只允许全体成员、用户、角色、岗位、部门和组织
     *
     * @param mode         包含或排除
     * @param type         规则类型
     * @param ids          用户、角色、岗位、部门或组织 ID
     * @param includeChild 部门、组织是否包含下级
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @Schema(name = "SysAnnouncementSaveDTO.Scope", title = "公告发布范围规则")
    public record Scope(
        @NotNull(message = "{message.validation.rule-mode.required}")
        @Schema(title = "包含或排除", example = "INCLUDE") ReceiverRuleMode mode,
        @NotNull(message = "{message.validation.rule-type.required}")
        @Schema(title = "规则类型", example = "DEPT") ReceiverRuleType type,
        @Schema(title = "ID 列表") List<Long> ids,
        @Schema(title = "是否包含下级", description = "只用于部门和组织。") Boolean includeChild) {
    }
}
