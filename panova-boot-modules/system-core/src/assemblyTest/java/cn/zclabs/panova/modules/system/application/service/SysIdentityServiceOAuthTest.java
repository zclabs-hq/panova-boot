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
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.dao.DuplicateKeyException;

import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 扫码平台账号身份的写入：已被他人绑定时拒绝，本人重复绑定只刷新昵称，换绑先删除原身份
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-29
 */
class SysIdentityServiceOAuthTest {

    /**
     * 当前用户 ID
     */
    private static final Long USER_ID = 7L;

    /**
     * 身份仓储
     */
    private SysIdentityRepository sysIdentityRepository;

    /**
     * 被测对象
     */
    private SysIdentityService sysIdentityService;

    @BeforeEach
    void setUp() {
        sysIdentityRepository = mock(SysIdentityRepository.class);
        sysIdentityService = new SysIdentityService(sysIdentityRepository);
    }

    @Test
    void subjectBoundToAnotherUserIsRejected() {
        when(sysIdentityRepository.findByTypeAndIdentifier(IdentityType.FEISHU, "on_union"))
            .thenReturn(identity(8L, "on_union", 1L));

        assertThatThrownBy(() -> sysIdentityService.bindOAuth(USER_ID, IdentityType.FEISHU, "on_union", "张三", Map.of()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.identity.oauth.taken"));
        verify(sysIdentityRepository, never()).save(any());
        verify(sysIdentityRepository, never()).remove(anyLong());
    }

    @Test
    void sameSubjectOnlyRefreshesProfile() {
        SysIdentity owned = identity(USER_ID, "on_union", 1L);
        when(sysIdentityRepository.findByTypeAndIdentifier(IdentityType.FEISHU, "on_union")).thenReturn(owned);
        when(sysIdentityRepository.update(owned)).thenReturn(true);

        sysIdentityService.bindOAuth(USER_ID, IdentityType.FEISHU, "on_union", " 张三 ", Map.of("openId", "ou_1"));

        assertThat(owned.getDisplayName()).isEqualTo("张三");
        assertThat(owned.getExtra()).isEqualTo("{\"openId\":\"ou_1\"}");
        verify(sysIdentityRepository, never()).save(any());
        verify(sysIdentityRepository, never()).remove(anyLong());
    }

    @Test
    void rebindRemovesPreviousIdentityBeforeSaving() {
        when(sysIdentityRepository.findByUserIdAndType(USER_ID, IdentityType.FEISHU))
            .thenReturn(identity(USER_ID, "on_old", 5L));

        sysIdentityService.bindOAuth(USER_ID, IdentityType.FEISHU, "on_new", "x".repeat(200), null);

        // 原身份先删除，释放每人每种方式一条的唯一索引，昵称截到列宽
        InOrder order = inOrder(sysIdentityRepository);
        order.verify(sysIdentityRepository).remove(5L);
        ArgumentCaptor<SysIdentity> saved = ArgumentCaptor.forClass(SysIdentity.class);
        order.verify(sysIdentityRepository).save(saved.capture());
        assertThat(saved.getValue().getIdentifier()).isEqualTo("on_new");
        assertThat(saved.getValue().getDisplayName()).hasSize(128);
        assertThat(saved.getValue().getExtra()).isNull();
        assertThat(saved.getValue().isVerified()).isTrue();
        assertThat(saved.getValue().isEnabled()).isTrue();
    }

    @Test
    void concurrentBindingOfSameSubjectIsReportedAsTaken() {
        doThrow(new DuplicateKeyException("uk_sys_identity_type_identifier")).when(sysIdentityRepository).save(any());

        assertThatThrownBy(() -> sysIdentityService.bindOAuth(USER_ID, IdentityType.WECOM, "zhangsan", null, Map.of()))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.identity.oauth.taken"));
    }

    @Test
    void contactTypeCannotBeBoundByScan() {
        assertThatThrownBy(() -> sysIdentityService.bindOAuth(USER_ID, IdentityType.EMAIL, "a@example.com", null, null))
            .isInstanceOfSatisfying(BizException.class,
                ex -> assertThat(ex.getMessageKey()).isEqualTo("system.identity.type.unsupported"));
    }

    private static SysIdentity identity(Long userId, String identifier, Long id) {
        SysIdentity identity = SysIdentity.builder().userId(userId).identityType(IdentityType.FEISHU)
            .identifier(identifier).verifiedFlag(1).status(1).build();
        identity.setId(id);
        return identity;
    }
}
