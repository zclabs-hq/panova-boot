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

import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;
import java.util.List;

/**
 * 公告管理视图
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@Schema(title = "公告")
public class SysAnnouncementVO implements Serializable {

    @Serial
    private static final long serialVersionUID = 3270981562846609153L;

    /**
     * ID
     */
    @Schema(title = "ID")
    private Long id;

    /**
     * 公告编号
     */
    @Schema(title = "公告编号")
    private String announcementNo;

    /**
     * 标题
     */
    @Schema(title = "标题")
    private String title;

    /**
     * 摘要
     */
    @Schema(title = "摘要")
    private String summary;

    /**
     * 栏目
     */
    @Schema(title = "栏目")
    private String sectionCode;

    /**
     * 紧急程度
     */
    @Schema(title = "紧急程度")
    private String urgency;

    /**
     * 发布部门 ID
     */
    @Schema(title = "发布部门 ID")
    private Long publishDeptId;

    /**
     * 发布部门名称
     */
    @Schema(title = "发布部门名称")
    private String publishDeptName;

    /**
     * 正文 HTML
     */
    @Schema(title = "正文 HTML")
    private String content;

    /**
     * 附件
     */
    @Schema(title = "附件")
    private List<SysAnnouncementAttachmentVO> attachments;

    /**
     * 发布范围
     */
    @Schema(title = "发布范围")
    private List<Scope> receiverScope;

    /**
     * 锁定接收人
     */
    @Schema(title = "锁定接收人")
    private boolean lockReceiverFlag;

    /**
     * 投放租户
     */
    @Schema(title = "投放租户")
    private String targetTenantMode;

    /**
     * 指定投放的租户
     */
    @Schema(title = "指定投放的租户")
    private List<Long> targetTenantIds;

    /**
     * 面向人员
     */
    @Schema(title = "面向人员")
    private String targetMemberType;

    /**
     * 阅读要求
     */
    @Schema(title = "阅读要求")
    private String readRequirement;

    /**
     * 统一回执截止时间
     */
    @Schema(title = "统一回执截止时间")
    private Instant receiptDeadline;

    /**
     * 展示方式
     */
    @Schema(title = "展示方式")
    private List<String> displayModes;

    /**
     * 置顶
     */
    @Schema(title = "置顶")
    private boolean topFlag;

    /**
     * 置顶到期时间
     */
    @Schema(title = "置顶到期时间")
    private Instant topUntil;

    /**
     * 发布提醒渠道
     */
    @Schema(title = "发布提醒渠道")
    private List<String> notifyChannels;

    /**
     * 定时发布时间
     */
    @Schema(title = "定时发布时间")
    private Instant scheduledAt;

    /**
     * 最近一次发布错误
     */
    @Schema(title = "最近一次发布错误")
    private String publishError;

    /**
     * 过期时间
     */
    @Schema(title = "过期时间")
    private Instant expireAt;

    /**
     * 状态
     */
    @Schema(title = "状态")
    private String status;

    /**
     * 实际发布时间
     */
    @Schema(title = "实际发布时间")
    private Instant publishedAt;

    /**
     * 撤回时间
     */
    @Schema(title = "撤回时间")
    private Instant withdrawnAt;

    /**
     * 撤回原因
     */
    @Schema(title = "撤回原因")
    private String withdrawReason;

    /**
     * 发布消息 ID
     */
    @Schema(title = "发布消息 ID")
    private Long messageId;

    /**
     * 创建人
     */
    @Schema(title = "创建人")
    private String createdByName;

    /**
     * 创建时间
     */
    @Schema(title = "创建时间")
    private Instant createdAt;

    /**
     * 更新时间
     */
    @Schema(title = "更新时间")
    private Instant updatedAt;

    /**
     * 版本号
     */
    @Schema(title = "版本号")
    private Integer version;

    /**
     * 公告发布范围中的一条规则
     *
     * @param mode         包含或排除
     * @param type         规则类型
     * @param ids          用户、角色、岗位、部门或组织 ID
     * @param includeChild 部门、组织是否包含下级
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @Schema(name = "SysAnnouncementVO.Scope", title = "公告发布范围规则")
    public record Scope(
        @Schema(title = "包含或排除") ReceiverRuleMode mode,
        @Schema(title = "规则类型") ReceiverRuleType type,
        @Schema(title = "ID 列表") List<Long> ids,
        @Schema(title = "是否包含下级") Boolean includeChild) implements Serializable {

        @Serial
        private static final long serialVersionUID = 2431585085297938313L;
    }
}
