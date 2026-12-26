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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.api.enums.*;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.time.Instant;
import java.util.List;

/**
 * 公告：一份内容面向一个范围的人发布
 * <p>
 * 普通公告每次查看都按当前发布范围判断可见性；锁定公告在发布时保存接收名单，查看时还须仍符合发布范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysAnnouncement extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 6219871503672108417L;

    /**
     * 所属租户 ID，平台公告为空
     */
    private Long tenantId;

    /**
     * 公告编号，发布时生成
     */
    private String announcementNo;

    /**
     * 标题
     */
    private String title;

    /**
     * 摘要
     */
    private String summary;

    /**
     * 栏目，字典 announcement_section
     */
    private String sectionCode;

    /**
     * 紧急程度
     */
    private MessagePriority urgency;

    /**
     * 发布部门 ID，手工填写时为空
     */
    private Long publishDeptId;

    /**
     * 发布部门名称
     */
    private String publishDeptName;

    /**
     * 清洗后的正文 HTML
     */
    private String content;

    /**
     * 附件文件 ID
     */
    private List<Long> attachmentFileIds;

    /**
     * 发布范围
     */
    private List<MessageReceiverRule> receiverScope;

    /**
     * 是否锁定接收人
     */
    private boolean lockReceiver;

    /**
     * 平台公告的投放租户
     */
    private AnnouncementTargetTenantMode targetTenantMode;

    /**
     * 平台公告指定投放的租户
     */
    private List<Long> targetTenantIds;

    /**
     * 平台公告在租户中面向的人员
     */
    private AnnouncementTargetMemberType targetMemberType;

    /**
     * 阅读要求
     */
    private AnnouncementReadRequirement readRequirement;

    /**
     * 统一回执截止时间
     */
    private Instant receiptDeadline;

    /**
     * 展示方式
     */
    private List<AnnouncementDisplayMode> displayModes;

    /**
     * 是否置顶
     */
    private boolean top;

    /**
     * 置顶到期时间
     */
    private Instant topUntil;

    /**
     * 发布提醒渠道
     */
    private List<MessageChannel> notifyChannels;

    /**
     * 定时发布时间
     */
    private Instant scheduledAt;

    /**
     * 最近一次发布错误
     */
    private String publishError;

    /**
     * 过期时间，为空表示长期有效
     */
    private Instant expireAt;

    /**
     * 状态
     */
    private AnnouncementStatus status;

    /**
     * 实际发布时间
     */
    private Instant publishedAt;

    /**
     * 撤回时间
     */
    private Instant withdrawnAt;

    /**
     * 撤回原因
     */
    private String withdrawReason;

    /**
     * 发布时生成的消息 ID，阅读和回执记录挂在这条消息上
     */
    private Long messageId;

    /**
     * 是否平台公告
     *
     * @return {@code boolean} 所属租户为空时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean platform() {
        return tenantId == null;
    }

    /**
     * 在指定时间是否对外可见：已发布、已到发布时间且未到过期时间；过期下线不依赖后台扫描
     *
     * @param now 当前时间
     * @return {@code boolean} 可见时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean liveAt(Instant now) {
        return status == AnnouncementStatus.PUBLISHED && publishedAt != null && !publishedAt.isAfter(now)
            && (expireAt == null || expireAt.isAfter(now));
    }

    /**
     * 在指定时间是否仍置顶
     *
     * @param now 当前时间
     * @return {@code boolean} 置顶且未到置顶到期时间时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean toppedAt(Instant now) {
        return top && (topUntil == null || topUntil.isAfter(now));
    }

    /**
     * 是否需要打开详情才算已读；必读和必读并回执的公告不参加“全部已读”
     *
     * @return {@code boolean} 有阅读要求时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean mustRead() {
        return readRequirement != AnnouncementReadRequirement.NONE;
    }

    /**
     * 是否需要回执
     *
     * @return {@code boolean} 必读并回执时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean needsReceipt() {
        return readRequirement == AnnouncementReadRequirement.RECEIPT;
    }

    /**
     * 写入发布错误，超出字段长度时截断
     *
     * @param error 发布错误，为空表示清除
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public void setPublishError(String error) {
        this.publishError = abbreviatePublishError(error);
    }

    /**
     * 将发布错误限制在公告表允许的长度内
     *
     * @param error 原始错误信息
     * @return {@link String} 错误摘要，原值为空时返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-26
     */
    private static String abbreviatePublishError(String error) {
        return StringUtils.abbreviate(error, SysMessage.ERROR_MAX);
    }

    /**
     * 发布前的时间校验，以未来的定时发布时间或当前时间为基准；过期须晚于该时间，置顶到期须在将来
     * 统一回执截止只用于必读并回执的锁定公告，须晚于发布时间且不晚于过期时间
     *
     * @param now 当前时间
     * @throws BizException 时间不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public void validateTimes(Instant now) {
        // 1. 确定本次发布时间，再校验过期和置顶时间
        Instant publishAt = scheduledAt != null && scheduledAt.isAfter(now) ? scheduledAt : now;
        if (expireAt != null && !expireAt.isAfter(publishAt)) {
            throw BizException.i18n("message.announcement.expire.invalid");
        }
        if (topUntil != null && !topUntil.isAfter(now)) {
            throw BizException.i18n("message.announcement.top-until.invalid");
        }

        // 2. 只有锁定接收人且要求回执时才能设置截止时间，截止须在发布后且不晚于过期
        if (receiptDeadline == null) {
            return;
        }
        if (readRequirement != AnnouncementReadRequirement.RECEIPT || !lockReceiver) {
            throw BizException.i18n("message.announcement.receipt-deadline.locked-only");
        }
        if (!receiptDeadline.isAfter(publishAt)) {
            throw BizException.i18n("message.announcement.receipt-deadline.before-publish");
        }
        if (expireAt != null && receiptDeadline.isAfter(expireAt)) {
            throw BizException.i18n("message.announcement.receipt-deadline.after-expire");
        }
    }

    /**
     * 已发布公告修改过期时间和置顶时的校验：过期须晚于发布时间，且不早于回执截止
     *
     * @param now 当前时间
     * @throws BizException 时间不合法时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public void validatePublishedTimes(Instant now) {
        if (expireAt != null && !expireAt.isAfter(publishedAt)) {
            throw BizException.i18n("message.announcement.expire.invalid");
        }
        if (expireAt != null && receiptDeadline != null && receiptDeadline.isAfter(expireAt)) {
            throw BizException.i18n("message.announcement.receipt-deadline.after-expire");
        }
        if (topUntil != null && !topUntil.isAfter(now)) {
            throw BizException.i18n("message.announcement.top-until.invalid");
        }
    }

    /**
     * 构建公告时不会调用实体的 setter，发布错误也要按相同的长度限制截断
     *
     * @param <C> 公告类型
     * @param <B> 构建器类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-26
     */
    public abstract static class SysAnnouncementBuilder<C extends SysAnnouncement, B extends SysAnnouncementBuilder<C, B>>
            extends BaseEntity.BaseEntityBuilder<C, B> {

        /**
         * 设置发布错误摘要
         *
         * @param error 原始错误信息
         * @return {@code B} 当前构建器
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-26
         */
        public B publishError(String error) {
            this.publishError = abbreviatePublishError(error);
            return self();
        }
    }
}
