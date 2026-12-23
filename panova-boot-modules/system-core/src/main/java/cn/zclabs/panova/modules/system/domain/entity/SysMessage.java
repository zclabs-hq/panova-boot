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
import cn.zclabs.panova.modules.system.api.enums.*;
import cn.zclabs.panova.modules.system.domain.valueobject.*;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import org.apache.commons.lang3.StringUtils;

import java.io.Serial;
import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * 消息：一次业务事件、一次手动发送或一次公告发布
 * <p>
 * 创建时只保存业务数据和规则，接收人在后台准备时才展开并写入投递记录；准备与投递写入在同一事务里完成
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysMessage extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -2915573620411248306L;

    /**
     * 消息中心错误摘要的最大长度，与消息、投递的 last_error 和公告的 publish_error 字段一致
     */
    public static final int ERROR_MAX = 1000;

    /**
     * 所属租户 ID，平台消息为空
     */
    private Long tenantId;

    /**
     * 来源
     */
    private MessageSourceType sourceType;

    /**
     * 来源 ID，公告发布和提醒时为公告 ID，业务发送时为业务传入的来源记录 ID
     */
    private Long sourceId;

    /**
     * 场景编码
     */
    private String sceneCode;

    /**
     * 发送方指定的模板编码；为空，或已不在场景的可用模板中时，使用场景的默认模板
     */
    private String templateCode;

    /**
     * 分类，冗余存储便于筛选
     */
    private MessageCategory category;

    /**
     * 优先级
     */
    private MessagePriority priority;

    /**
     * 幂等键，同一工作区、同一场景下唯一
     */
    private String bizKey;

    /**
     * 发送时的具体标题，业务通知在首次生成内容时保存
     */
    private String title;

    /**
     * 业务变量
     */
    @Builder.Default
    private Map<String, Object> variables = Map.of();

    /**
     * 人员基准对应的用户 ID
     */
    @Builder.Default
    private Map<String, List<Long>> related = Map.of();

    /**
     * 外部联系人，键为联系人编码
     */
    @Builder.Default
    private Map<String, MessageStoredContact> contacts = Map.of();

    /**
     * 业务代码补入的接收人
     */
    @Builder.Default
    private MessageExtraReceivers extraReceivers = new MessageExtraReceivers(List.of(), List.of());

    /**
     * 手动发送本次选择的范围；业务消息为空，按场景规则展开
     */
    private List<MessageReceiverRule> receiverRulesOverride;

    /**
     * 本次选择的渠道；为空时不额外收窄
     */
    private List<MessageChannel> requestedChannels;

    /**
     * 手动发送的内容
     */
    private MessageManualContent manualContent;

    /**
     * 组织基准：单据所属组织
     */
    private Long anchorOrgId;

    /**
     * 组织基准：单据所属部门
     */
    private Long anchorDeptId;

    /**
     * 站内信跳转目标
     */
    private MessageAction action;

    /**
     * 消息附件文件 ID，供站内信查看和邮件发送使用
     */
    @Builder.Default
    private List<Long> attachmentFileIds = List.of();

    /**
     * 操作人 ID
     */
    private Long operatorId;

    /**
     * 计划发送时间
     */
    private Instant sendAt;

    /**
     * 最近一次成功发送时间，公告发布消息包含实际发布时间
     */
    private Instant sentAt;

    /**
     * 状态
     */
    private MessageStatus status;

    /**
     * 接收人数
     */
    private Integer receiverCount;

    /**
     * 成功投递数
     */
    private Integer successCount;

    /**
     * 失败投递数
     */
    private Integer failedCount;

    /**
     * 错误摘要
     */
    private String lastError;

    /**
     * 保存首次生成的标题，并记录最近一次成功发送时间
     *
     * @param delivery 本次生成的投递
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void recordDelivery(SysMessageDelivery delivery) {
        if (StringUtils.isBlank(title)) {
            title = StringUtils.trimToNull(delivery.getTitle());
        }
        Instant deliveredAt = delivery.getSentAt();
        if (delivery.getStatus() != MessageDeliveryStatus.SUCCEEDED || deliveredAt == null
            || (sentAt != null && !deliveredAt.isAfter(sentAt))) {
            return;
        }

        sentAt = deliveredAt;
    }

    /**
     * 是否手动发送的消息；手动消息按保存的范围和正文准备，不读通用模板
     *
     * @return {@code boolean} 是手动消息时返回 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public boolean manual() {
        return sourceType == MessageSourceType.MANUAL;
    }

    /**
     * 写入错误摘要，超出字段长度时截断
     *
     * @param error 错误摘要，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    public void setLastError(String error) {
        this.lastError = StringUtils.abbreviate(error, ERROR_MAX);
    }
}
