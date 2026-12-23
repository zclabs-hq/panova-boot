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

import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.system.domain.entity.SysIdentity;
import cn.zclabs.panova.modules.system.api.enums.IdentityType;
import cn.zclabs.panova.modules.system.domain.repository.SysIdentityRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

/**
 * 验证账号和联系方式创建时保存的凭据、验证时间与启用状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
class SysIdentityServiceTest {

    /** 身份仓储 */
    private SysIdentityRepository sysIdentityRepository;

    /** 身份服务 */
    private SysIdentityService sysIdentityService;

    @BeforeEach
    void setUp() {
        sysIdentityRepository = mock(SysIdentityRepository.class);
        sysIdentityService = new SysIdentityService(sysIdentityRepository);
    }

    @Test
    void createsVerifiedAccountWithEncodedCredential() {
        Instant before = Instant.now();

        sysIdentityService.createAccountIdentity(7L, "demo", "encoded-password");

        ArgumentCaptor<SysIdentity> saved = ArgumentCaptor.forClass(SysIdentity.class);
        verify(sysIdentityRepository).save(saved.capture());
        SysIdentity identity = saved.getValue();
        assertThat(identity.getUserId()).isEqualTo(7L);
        assertThat(identity.getIdentityType()).isEqualTo(IdentityType.ACCOUNT);
        assertThat(identity.getIdentifier()).isEqualTo("demo");
        assertThat(identity.getCredential()).isEqualTo("encoded-password");
        assertThat(identity.isVerified()).isTrue();
        assertThat(identity.isEnabled()).isTrue();
        assertThat(identity.getVerifiedAt()).isBetween(before, Instant.now());
    }

    @Test
    void createsAccountNormalizedToAsciiWhitelist() {
        sysIdentityService.createAccountIdentity(7L, " Ｄｅｍｏ＿１ ", "encoded-password");

        ArgumentCaptor<SysIdentity> saved = ArgumentCaptor.forClass(SysIdentity.class);
        verify(sysIdentityRepository).save(saved.capture());
        assertThat(saved.getValue().getIdentifier()).isEqualTo("Demo_1");
    }

    @ParameterizedTest
    @ValueSource(strings = {"ab", "has space", "中文账号", "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa", ""})
    void createsAccountRejectsOutOfWhitelist(String identifier) {
        assertThatThrownBy(() -> sysIdentityService.createAccountIdentity(7L, identifier, "encoded-password"))
            .isInstanceOf(BizException.class);
        verify(sysIdentityRepository, never()).save(any());
    }

    @ParameterizedTest
    @EnumSource(value = IdentityType.class, names = {"EMAIL", "PHONE"})
    void createsVerifiedContactWithoutCredential(IdentityType identityType) {
        String identifier = identityType == IdentityType.EMAIL ? "demo@example.com" : "+8613800138000";
        Instant before = Instant.now();

        SysIdentity identity = sysIdentityService.bindContact(7L, identityType, identifier);

        verify(sysIdentityRepository).save(identity);
        assertThat(identity.getUserId()).isEqualTo(7L);
        assertThat(identity.getIdentityType()).isEqualTo(identityType);
        assertThat(identity.getIdentifier()).isEqualTo(identifier);
        assertThat(identity.getCredential()).isNull();
        assertThat(identity.isVerified()).isTrue();
        assertThat(identity.isEnabled()).isTrue();
        assertThat(identity.getVerifiedAt()).isBetween(before, Instant.now());
    }

    @Test
    void removesAllIdentitiesForDeletedUsers() {
        sysIdentityService.removeByUserIds(List.of(7L, 8L));

        verify(sysIdentityRepository).removeByUserIds(List.of(7L, 8L));
    }

    @Test
    void removeByUserIdsIgnoresEmptyCollection() {
        sysIdentityService.removeByUserIds(List.of());
        sysIdentityService.removeByUserIds(null);

        verify(sysIdentityRepository, never()).removeByUserIds(any());
    }
}
