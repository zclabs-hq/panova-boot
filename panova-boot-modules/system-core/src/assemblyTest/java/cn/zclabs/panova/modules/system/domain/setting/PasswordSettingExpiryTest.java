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

package cn.zclabs.panova.modules.system.domain.setting;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 到期状态按整天计算，提醒窗口的起算上限与逐个计算的剩余天数边界一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-15
 */
class PasswordSettingExpiryTest {

    /** 90 天有效期、到期前 7 天提醒的策略 */
    private static final PasswordSetting POLICY = new PasswordSetting(8, true, true, true, false, 90, 7, false);

    /** 计算基准时间 */
    private static final Instant NOW = Instant.parse("2026-10-25T01:00:00Z");

    @Test
    void remainingDaysCountWholeDaysSinceAnchor() {
        Instant anchor = NOW.minus(Duration.ofDays(85).plusHours(5));

        PasswordSetting.Expiry expiry = POLICY.expiryOf(anchor, NOW);

        assertEquals(5, expiry.daysRemaining());
        assertEquals(anchor.plus(Duration.ofDays(90)), expiry.expireAt());
        assertFalse(expiry.expired());
    }

    @Test
    void passwordExpiresOnceNoWholeDayRemains() {
        assertTrue(POLICY.expiryOf(NOW.minus(Duration.ofDays(90)), NOW).expired());
        assertTrue(POLICY.expiryOf(NOW.minus(Duration.ofDays(120)), NOW).expired());
        assertFalse(POLICY.expiryOf(NOW.minus(Duration.ofDays(89).plusHours(23)), NOW).expired());
    }

    @Test
    void remindAnchorBeforeMatchesRemindWindowBoundary() {
        Instant anchorBefore = POLICY.remindAnchorBefore(NOW);

        assertEquals(NOW.minus(Duration.ofDays(83)), anchorBefore);
        assertEquals(7, POLICY.expiryOf(anchorBefore, NOW).daysRemaining());
        assertEquals(8, POLICY.expiryOf(anchorBefore.plusSeconds(1), NOW).daysRemaining());
    }
}
