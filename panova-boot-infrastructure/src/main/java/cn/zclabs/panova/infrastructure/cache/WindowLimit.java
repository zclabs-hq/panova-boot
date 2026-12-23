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

package cn.zclabs.panova.infrastructure.cache;

import java.time.Duration;

/**
 * 窗口计数的一项限额，供 {@link RedisClient#incrementWithinLimits} 使用
 * <p>
 * 窗口从新建计数键时开始计时，不随计数续期；窗口内计数达到上限后，要等计数键过期才能再计数
 *
 * @param key    计数键
 * @param limit  窗口内最多计数的次数
 * @param window 窗口时长，至少 1 毫秒
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-24
 */
public record WindowLimit(String key, long limit, Duration window) {

    /**
     * 拒绝不足 1 毫秒的窗口，避免 PEXPIRE 0 直接删除计数键
     *
     * @param key    计数键
     * @param limit  窗口内最多计数的次数
     * @param window 窗口时长
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    public WindowLimit {
        if (window.toMillis() <= 0) {
            throw new IllegalArgumentException("计数窗口必须至少为 1 毫秒");
        }
    }

    /**
     * 一组限额的计数结果，由 {@link RedisClient#incrementWithinLimits} 返回
     *
     * @param blockedIndex     第一个已达上限的限额在入参列表中的下标，都未达上限时为 -1
     * @param retryAfterMillis 该计数键的剩余毫秒，都未达上限时为 0
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-24
     */
    public record Result(int blockedIndex, long retryAfterMillis) {

        /**
         * 都未达到上限，各计数已加一
         */
        public static final Result PASSED = new Result(-1, 0L);

        /**
         * 是否有计数键已达上限
         *
         * @return {@code boolean} true 表示本次没有计数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-01-24
         */
        public boolean blocked() {
            return blockedIndex >= 0;
        }
    }
}
