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

package cn.zclabs.panova.modules.system.infrastructure.message.scene;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 租户加入邀请的消息场景
 * <p>
 * 邀请发出时指定接收人，默认渠道为站内信和邮件，站内信链接到个人中心
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Component
public class SysTenantMessageSceneProvider implements MessageSceneProvider {

    /**
     * 邀请站内信的跳转目标，被邀请人在个人中心的「我的邀请」处理
     */
    public static final String INVITATION_ROUTE = "Profile";

    /**
     * 租户加入邀请：租户管理员邀请已有账号加入本租户，被邀请人同意后建立成员关系
     */
    public static final MessageSceneDefinition TENANT_INVITATION = MessageSceneDefinition
        .builder("system.tenant.invitation")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.IMPORTANT)
        .variable("tenantName", MessageVariableType.STRING, 64, "示例租户")
        .variable("inviterName", MessageVariableType.STRING, 64, "张三")
        .variable("expireAt", MessageVariableType.STRING, 40, "2026-11-29T08:00:00Z")
        .action(INVITATION_ROUTE, "profileSection")
        .defaultChannels(MessageChannel.IN_APP, MessageChannel.EMAIL)
        .explicitReceivers()
        .build();

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    @Override
    public List<MessageSceneDefinition> scenes() {
        return List.of(TENANT_INVITATION);
    }
}
