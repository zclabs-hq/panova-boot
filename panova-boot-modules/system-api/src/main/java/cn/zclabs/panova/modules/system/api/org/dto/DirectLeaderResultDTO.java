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

package cn.zclabs.panova.modules.system.api.org.dto;

import cn.zclabs.panova.common.enums.LeaderState;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 某一级直属上级的查询结果
 *
 * @param userIds 这一级的上级用户 ID，按解析顺序；已到顶或有循环时为空
 * @param state   结果类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-15
 */
public record DirectLeaderResultDTO(List<Long> userIds, LeaderState state) implements Serializable {

    @Serial
    private static final long serialVersionUID = 6182930457712094381L;

    /**
     * 找到上级
     *
     * @param userIds 上级用户 ID
     * @return {@link DirectLeaderResultDTO} 结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static DirectLeaderResultDTO found(List<Long> userIds) {
        return new DirectLeaderResultDTO(List.copyOf(userIds), LeaderState.FOUND);
    }

    /**
     * 没有上级的结果
     *
     * @param state 已到顶或有循环
     * @return {@link DirectLeaderResultDTO} 结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-15
     */
    public static DirectLeaderResultDTO none(LeaderState state) {
        return new DirectLeaderResultDTO(List.of(), state);
    }
}
