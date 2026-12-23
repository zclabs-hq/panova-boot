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

import cn.zclabs.panova.common.util.CollectionUtils;
import org.jetbrains.annotations.PropertyKey;

import java.util.List;

/**
 * 计算接收人时跳过的规则或地址，页面预览和发送记录据此说明原因
 *
 * @param position   规则序号，从 1 开始；业务代码补入的接收人为空
 * @param messageKey 原因的 i18n 键
 * @param args       i18n 参数；渠道以 {@link cn.zclabs.panova.common.enums.MessageChannel}、名称以 {@link Label} 传入，展示时再翻译
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record MessageReceiverIssue(Integer position, String messageKey, List<Object> args) {

    /**
     * 参数复制为不可变列表
     *
     * @param position   规则序号
     * @param messageKey 原因的 i18n 键
     * @param args       i18n 参数；渠道以 {@link cn.zclabs.panova.common.enums.MessageChannel}、名称以 {@link Label} 传入，展示时再翻译
     */
    public MessageReceiverIssue {
        args = CollectionUtils.copyList(args);
    }

    /**
     * 创建问题记录
     *
     * @param position   规则序号，业务代码补入时为空
     * @param messageKey 原因的 i18n 键
     * @param args       i18n 参数；渠道以 {@link cn.zclabs.panova.common.enums.MessageChannel}、名称以 {@link Label} 传入，展示时再翻译
     * @return {@link MessageReceiverIssue} 问题记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static MessageReceiverIssue of(Integer position, @PropertyKey(resourceBundle = "i18n.messages") String messageKey, Object... args) {
        return new MessageReceiverIssue(position, messageKey, List.of(args));
    }

    /**
     * 需要按当前语言翻译的参数，例如人员基准名称
     *
     * @param key i18n 键
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public record Label(@PropertyKey(resourceBundle = "i18n.messages") String key) {
    }
}
