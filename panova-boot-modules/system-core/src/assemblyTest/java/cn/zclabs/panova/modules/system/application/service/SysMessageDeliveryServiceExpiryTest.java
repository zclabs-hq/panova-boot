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

package cn.zclabs.panova.modules.system.application.service;

import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.setting.MessageSetting;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 发送明细清理按平台设置的保留天数计算截止时间，0 表示不清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageDeliveryServiceExpiryTest {

    /** 投递仓储替身 */
    @Mock
    private SysMessageDeliveryRepository sysMessageDeliveryRepository;

    /** 系统设置替身 */
    @Mock
    private SysSettingValueService sysSettingValueService;

    /** 被测投递用例 */
    @InjectMocks
    private SysMessageDeliveryService service;

    @Test
    void cutoffFollowsThePlatformRetentionDays() {
        MessageSetting setting = MessageSetting.builder().deliveryRetentionDays(90).build();
        when(sysSettingValueService.getMessageSetting(null)).thenReturn(setting);
        when(sysMessageDeliveryRepository.removeExpired(any(), eq(500))).thenReturn(12);

        Instant before = Instant.now();
        int removed = service.removeExpired(500);
        Instant after = Instant.now();

        assertThat(removed).isEqualTo(12);
        ArgumentCaptor<Instant> cutoff = ArgumentCaptor.forClass(Instant.class);
        verify(sysMessageDeliveryRepository).removeExpired(cutoff.capture(), eq(500));
        assertThat(cutoff.getValue()).isBetween(before.minus(Duration.ofDays(90)), after.minus(Duration.ofDays(90)));
    }

    @Test
    void zeroRetentionKeepsEverything() {
        when(sysSettingValueService.getMessageSetting(null)).thenReturn(MessageSetting.defaultSetting());

        assertThat(service.removeExpired(500)).isZero();
        verify(sysMessageDeliveryRepository, never()).removeExpired(any(), anyInt());
    }

    @Test
    void defaultRetentionKeepsEverything() {
        assertThat(MessageSetting.defaultSetting().deliveryRetentionDays()).isZero();
    }
}
