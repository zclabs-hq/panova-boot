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

import lombok.Builder;

import java.util.List;

/**
 * 已合并并筛选为当前工作区有效成员的接收人，外部地址按渠道和地址去重
 * 发送渠道在投递准备时确定
 *
 * @param userIds   内部用户 ID，按首次出现的顺序
 * @param externals 外部接收人
 * @param issues    跳过的规则和地址
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Builder
public record MessageReceiverResult(List<Long> userIds, List<MessageExternalReceiver> externals,
                                    List<MessageReceiverIssue> issues) {

    /**
     * 列表复制为不可变列表
     *
     * @param userIds   内部用户 ID
     * @param externals 外部接收人
     * @param issues    跳过的规则和地址
     */
    public MessageReceiverResult {
        userIds = List.copyOf(userIds);
        externals = List.copyOf(externals);
        issues = List.copyOf(issues);
    }

    /**
     * 是否没有任何接收人
     *
     * @return {@code boolean} 内部用户和外部地址都为空时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean empty() {
        return userIds.isEmpty() && externals.isEmpty();
    }
}
