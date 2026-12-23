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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.modules.system.domain.entity.SysTenant.SubscriptionState;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 租户订阅状态：提醒窗口包含起止日期，到期当天仍有效，宽限期截止日当天仍可进入，未设置到期日表示不限期
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-08
 */
class SysTenantSubscriptionTest {

    /**
     * 固定的判断日期
     */
    private static final LocalDate TODAY = LocalDate.of(2026, 11, 14);

    @Test
    void expiringWithinReminderWindowIncludesBoundary() {
        assertThat(tenant(TODAY.plusDays(7), 3).subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.EXPIRING);
        assertThat(tenant(TODAY.plusDays(8), 3).subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.ACTIVE);
        assertThat(tenant(TODAY.plusDays(10), 3).subscriptionState(TODAY, 10)).isEqualTo(SubscriptionState.EXPIRING);
    }

    @Test
    void expiryDayIsStillExpiring() {
        SysTenant tenant = tenant(TODAY, 0);
        assertThat(tenant.subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.EXPIRING);
        assertThat(tenant.subscriptionState(TODAY, 0)).isEqualTo(SubscriptionState.EXPIRING);
        assertThat(tenant.graceUntil()).isEqualTo(TODAY);
    }

    @Test
    void graceUntilLastDayIsGrace() {
        SysTenant tenant = tenant(TODAY.minusDays(3), 3);
        assertThat(tenant.graceUntil()).isEqualTo(TODAY);
        assertThat(tenant.subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.GRACE);
        assertThat(tenant(TODAY.minusDays(1), 3).subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.GRACE);
    }

    @Test
    void afterGraceIsExpired() {
        assertThat(tenant(TODAY.minusDays(4), 3).subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.EXPIRED);
        assertThat(tenant(TODAY.minusDays(1), 0).subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.EXPIRED);
        assertThat(tenant(LocalDate.now(SysTenant.EXPIRATION_ZONE).minusDays(4), 3).isExpired()).isTrue();
        assertThat(tenant(LocalDate.now(SysTenant.EXPIRATION_ZONE).minusDays(3), 3).isExpired()).isFalse();
    }

    @Test
    void withoutExpiredDateNeverExpires() {
        SysTenant tenant = tenant(null, 3);
        assertThat(tenant.graceUntil()).isNull();
        assertThat(tenant.subscriptionState(TODAY, 7)).isEqualTo(SubscriptionState.ACTIVE);
        assertThat(tenant.isExpired()).isFalse();
    }

    /**
     * 构造带到期日和宽限天数的租户
     *
     * @param expiredDate 到期日
     * @param graceDays   宽限天数
     * @return {@link SysTenant} 租户
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-08
     */
    private static SysTenant tenant(LocalDate expiredDate, int graceDays) {
        SysTenant tenant = new SysTenant();
        tenant.setExpiredDate(expiredDate);
        tenant.setGraceDays(graceDays);
        return tenant;
    }
}
