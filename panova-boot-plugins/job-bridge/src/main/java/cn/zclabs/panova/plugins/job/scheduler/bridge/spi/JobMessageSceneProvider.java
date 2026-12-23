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

package cn.zclabs.panova.plugins.job.scheduler.bridge.spi;

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.api.enums.MessageVariableType;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneProvider;

import java.util.List;

/**
 * 任务调度的消息场景；预置模板按场景编码由迁移脚本写入平台模板
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-25
 */
public class JobMessageSceneProvider implements MessageSceneProvider {

    /**
     * 执行器名称变量的最大长度，告警发送方按此截断
     */
    public static final int EXECUTOR_NAME_MAX_LENGTH = 100;

    /**
     * 任务描述变量的最大长度，告警发送方按此截断
     */
    public static final int TASK_DESC_MAX_LENGTH = 255;

    /**
     * 告警内容变量的最大长度，告警发送方按此截断
     */
    public static final int ALARM_CONTENT_MAX_LENGTH = 2000;

    /**
     * 任务执行失败告警：发给任务配置的告警邮箱，接收人只来自任务配置
     */
    public static final MessageSceneDefinition TASK_FAILED = MessageSceneDefinition.builder("job.task.failed")
        .category(MessageCategory.SYSTEM)
        .priority(MessagePriority.IMPORTANT)
        .variable("executorName", MessageVariableType.STRING, EXECUTOR_NAME_MAX_LENGTH, "默认执行器")
        .variable("taskId", MessageVariableType.STRING, 32, "12")
        .variable("taskDesc", MessageVariableType.STRING, TASK_DESC_MAX_LENGTH, "每日对账")
        .variable("executionId", MessageVariableType.STRING, 32, "1024")
        .variable("alarmContent", MessageVariableType.STRING, ALARM_CONTENT_MAX_LENGTH, "HandleCode=执行超时")
        .defaultChannels(MessageChannel.EMAIL)
        .explicitReceivers()
        .build();

    /**
     * {@inheritDoc}
     *
     * @return {@link List} 任务调度消息场景列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-07-25
     */
    @Override
    public List<MessageSceneDefinition> scenes() {
        return List.of(TASK_FAILED);
    }
}
