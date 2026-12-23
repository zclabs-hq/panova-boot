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

package cn.zclabs.panova.modules.system.domain.event;

import cn.zclabs.panova.common.event.BaseDomainEvent;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import lombok.Builder;
import lombok.Getter;

import java.util.Set;

/**
 * 一些用户的站内收件箱有变化，事务提交后提示他们的在线会话刷新未读数和列表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@Getter
public class MessageInboxChangedEvent extends BaseDomainEvent {

    /**
     * 消息所属工作区，平台为空
     */
    private final Long tenantId;

    /**
     * 收件箱有变化的用户
     */
    private final Set<Long> userIds;

    /**
     * 有变化的页签
     */
    private final MessageInboxKind kind;

    /**
     * 是否涉及待办类站内信
     */
    private final boolean todo;

    /**
     * 构造收件箱变化事件
     *
     * @param tenantId 消息所属工作区，平台为空
     * @param userIds  收件箱有变化的用户
     * @param kind     有变化的页签
     * @param bizKey   变化的站内信业务键或业务键前缀，以待办前缀开头时前端刷新待办，可为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-18
     */
    @Builder
    public MessageInboxChangedEvent(Long tenantId, Set<Long> userIds, MessageInboxKind kind, String bizKey) {
        super();
        this.tenantId = tenantId;
        this.userIds = Set.copyOf(userIds);
        this.kind = kind;
        this.todo = MessageSendCommandDTO.isTodoBizKey(bizKey);
    }
}
