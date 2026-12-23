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
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;
import org.springframework.stereotype.Component;

import java.util.List;

/**
 * 系统通知场景：手动发送、公告提醒和租户到期提醒
 * <p>
 * 接收人由调用方指定：手动发送按填写的范围，公告提醒按公告范围和未读情况，租户到期提醒发给所有者和租户管理员
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Component
public class SysNoticeMessageSceneProvider implements MessageSceneProvider {

    /**
     * 公告提醒的跳转目标：个人的“我的消息”页，按公告 ID 打开公告页签
     */
    public static final String ANNOUNCEMENT_ROUTE = "Message";

    /**
     * 管理员手动发送通知
     */
    public static final MessageSceneDefinition MANUAL = MessageSceneDefinition.builder("system.manual")
        .category(MessageCategory.SYSTEM)
        .defaultChannels(MessageChannel.IN_APP)
        .explicitReceivers()
        .build();

    /**
     * 公告发布提醒；接收人由公告范围决定，站内渠道只提示前端重新查询公告，不另建站内信
     */
    public static final MessageSceneDefinition ANNOUNCEMENT_PUBLISH = MessageSceneDefinition
        .builder("system.announcement.publish")
        .category(MessageCategory.SYSTEM)
        .variable("title", MessageVariableType.STRING, 200, "关于国庆节放假安排的通知")
        .variable("announcementNo", MessageVariableType.STRING, 64, "〔2026〕12号")
        .variable("publishDeptName", MessageVariableType.STRING, 100, "行政部")
        .variable("summary", MessageVariableType.STRING, 500, "10 月 1 日至 7 日放假调休，共 7 天")
        .action(ANNOUNCEMENT_ROUTE, "announcementId")
        .defaultChannels(MessageChannel.IN_APP)
        .explicitReceivers()
        .build();

    /**
     * 提醒未读或未回执的公告
     */
    public static final MessageSceneDefinition ANNOUNCEMENT_REMIND = MessageSceneDefinition
        .builder("system.announcement.remind")
        .category(MessageCategory.SYSTEM)
        .variable("title", MessageVariableType.STRING, 200, "关于国庆节放假安排的通知")
        .variable("announcementNo", MessageVariableType.STRING, 64, "〔2026〕12号")
        .variable("publishDeptName", MessageVariableType.STRING, 100, "行政部")
        .action(ANNOUNCEMENT_ROUTE, "announcementId")
        .defaultChannels(MessageChannel.IN_APP)
        .explicitReceivers()
        .build();

    /**
     * 租户到期站内提醒，接收人由任务指定，不使用短信或邮件额度
     */
    public static final MessageSceneDefinition TENANT_EXPIRING = MessageSceneDefinition
        .builder("system.tenant.expiring")
        .category(MessageCategory.SYSTEM)
        .variable("tenantName", MessageVariableType.STRING, 64, "示例租户")
        .variable("expireDate", MessageVariableType.STRING, 10, "2026-11-30")
        .variable("graceUntil", MessageVariableType.STRING, 10, "2026-12-03")
        .defaultChannels(MessageChannel.IN_APP)
        .explicitReceivers()
        .build();

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    @Override
    public List<MessageSceneDefinition> scenes() {
        return List.of(MANUAL, ANNOUNCEMENT_PUBLISH, ANNOUNCEMENT_REMIND, TENANT_EXPIRING);
    }
}
