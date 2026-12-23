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
import cn.zclabs.panova.modules.system.domain.enums.ReceiverRuleSkip;

import java.util.Collection;
import java.util.List;

/**
 * 一条接收人规则命中的用户；规则被跳过时用户为空，并带上原因
 *
 * @param userIds 命中的用户 ID，尚未按工作区成员筛选
 * @param skip    跳过原因，正常计算时为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public record ReceiverRuleUsers(List<Long> userIds, ReceiverRuleSkip skip) {

    /**
     * 用户 ID 复制为不可变列表
     *
     * @param userIds 命中的用户 ID
     * @param skip    跳过原因
     */
    public ReceiverRuleUsers {
        userIds = CollectionUtils.copyList(userIds);
    }

    /**
     * 正常计算的结果
     *
     * @param userIds 命中的用户 ID
     * @return {@link ReceiverRuleUsers} 结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleUsers of(Collection<Long> userIds) {
        return new ReceiverRuleUsers(List.copyOf(userIds), null);
    }

    /**
     * 跳过的结果
     *
     * @param skip 跳过原因
     * @return {@link ReceiverRuleUsers} 结果，用户为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public static ReceiverRuleUsers skipped(ReceiverRuleSkip skip) {
        return new ReceiverRuleUsers(List.of(), skip);
    }
}
