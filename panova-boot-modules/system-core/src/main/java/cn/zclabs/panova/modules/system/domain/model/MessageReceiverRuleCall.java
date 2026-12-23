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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.modules.system.api.message.receiver.dto.MessageReceiverContextDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import org.jetbrains.annotations.PropertyKey;

import java.util.List;

/**
 * 计算接收人时的一条规则及其上下文；跳过规则时把原因记在问题列表里，并标上规则序号
 *
 * @param definition 场景定义
 * @param rule       规则
 * @param position   规则序号，从 1 开始
 * @param context    相关人和组织基准
 * @param issues     问题记录，所有规则共用
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageReceiverRuleCall(MessageSceneDefinition definition, MessageReceiverRule rule, int position,
                                      MessageReceiverContextDTO context, List<MessageReceiverIssue> issues) {

    /**
     * @return {@link Long} 工作区租户 ID，平台为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public Long tenantId() {
        return context.tenantId();
    }

    /**
     * 记录跳过原因
     *
     * @param messageKey 原因的 i18n 键
     * @param args       参数
     * @param <T>        结果元素类型
     * @return {@link List} 空列表，便于直接作为规则结果返回
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public <T> List<T> skip(@PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... args) {
        issues.add(MessageReceiverIssue.of(position, messageKey, args));
        return List.of();
    }
}
