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

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.domain.enums.MessageInboxKind;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.support.StaticMessageSource;

import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 按业务键前缀记为已读：在当前工作区执行，只提示有变化的用户刷新，空前缀直接拒绝
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageInboxBizKeyReadTest {

    /** 测试工作区 */
    private static final Long TENANT = 10L;

    /** 审批事项的消息场景 */
    private static final String SCENE = "flow.matter.sales";

    /** 实例 1 的待办通知前缀 */
    private static final String PREFIX = "todo:1:";

    /** 投递仓储替身 */
    @Mock
    private SysMessageDeliveryRepository repository;

    /** 已读变化通知替身 */
    @Mock
    private ApplicationEventPublisher events;

    /** 被测消息用例 */
    @InjectMocks
    private SysMessageDeliveryService service;

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);
        WorkspaceTestSupport.enter(TENANT);
    }

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void changedUsersOfCurrentWorkspaceAreNotified() {
        when(repository.updateInboxReadByBizKeyPrefix(eq(TENANT), eq(List.of(7L, 9L)), eq(SCENE), eq(PREFIX), any()))
            .thenReturn(Set.of(7L));

        service.updateInboxReadByBizKeyPrefix(SCENE, PREFIX, List.of(7L, 9L));

        ArgumentCaptor<MessageInboxChangedEvent> captor = ArgumentCaptor.forClass(MessageInboxChangedEvent.class);
        verify(events).publishEvent(captor.capture());
        assertThat(captor.getValue().getTenantId()).isEqualTo(TENANT);
        assertThat(captor.getValue().getUserIds()).containsExactly(7L);
        assertThat(captor.getValue().getKind()).isEqualTo(MessageInboxKind.MESSAGE);
    }

    @Test
    void nothingChangedPublishesNoEvent() {
        when(repository.updateInboxReadByBizKeyPrefix(eq(TENANT), eq(List.of(7L)), eq(SCENE), eq(PREFIX), any()))
            .thenReturn(Set.of());

        service.updateInboxReadByBizKeyPrefix(SCENE, PREFIX, List.of(7L));

        verifyNoInteractions(events);
    }

    @Test
    void blankPrefixIsRejectedAndEmptyUsersAreIgnored() {
        assertThatThrownBy(() -> service.updateInboxReadByBizKeyPrefix(SCENE, " ", List.of(7L)))
            .isInstanceOf(BizException.class)
            .hasMessageContaining("message.send.biz-key.invalid");
        service.updateInboxReadByBizKeyPrefix(SCENE, PREFIX, List.of());

        verifyNoInteractions(repository, events);
    }
}
