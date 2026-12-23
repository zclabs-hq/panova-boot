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

package cn.zclabs.panova.modules.system.domain.valueobject;

import java.util.Collection;
import java.util.Set;
import java.util.function.Supplier;

/**
 * 公告在一个工作区的可见范围：{@code everyone} 为真时是工作区全部有效成员减去 {@code userIds}，否则就是 {@code userIds}
 *
 * @param everyone 是否面向全体有效成员
 * @param userIds  面向全体时为排除的用户，否则为可见用户
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public record AnnouncementAudience(boolean everyone, Set<Long> userIds) {

    /**
     * 没有可见人员
     */
    public static final AnnouncementAudience NOBODY = new AnnouncementAudience(false, Set.of());

    /**
     * 只有给定用户可见
     *
     * @param userIds 可见用户
     * @return {@link AnnouncementAudience} 可见范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public static AnnouncementAudience only(Collection<Long> userIds) {
        return new AnnouncementAudience(false, Set.copyOf(userIds));
    }

    /**
     * 全体有效成员减去给定用户可见
     *
     * @param excludedUserIds 排除的用户
     * @return {@link AnnouncementAudience} 可见范围
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public static AnnouncementAudience everyoneExcept(Collection<Long> excludedUserIds) {
        return new AnnouncementAudience(true, Set.copyOf(excludedUserIds));
    }

    /**
     * 判断用户是否可见；面向全体时还要求用户是有效成员，由调用方按需查询
     *
     * @param userId       用户 ID
     * @param activeMember 用户是否是该工作区的有效成员
     * @return {@code boolean} 是否可见
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-25
     */
    public boolean contains(Long userId, Supplier<Boolean> activeMember) {
        return everyone ? !userIds.contains(userId) && activeMember.get() : userIds.contains(userId);
    }
}
