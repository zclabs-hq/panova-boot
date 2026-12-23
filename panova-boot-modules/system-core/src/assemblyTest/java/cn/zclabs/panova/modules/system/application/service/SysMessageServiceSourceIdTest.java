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
import cn.zclabs.panova.modules.system.api.enums.MessageCategory;
import cn.zclabs.panova.modules.system.api.message.dto.MessageSendCommandDTO;
import cn.zclabs.panova.modules.system.api.message.scene.spi.MessageSceneDefinition;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageRepository;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageSceneRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 业务发送时传入的来源记录 ID 写入消息，未传时保持为空
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageServiceSourceIdTest {

    /** 测试使用的业务场景 */
    private static final MessageSceneDefinition SCENE = MessageSceneDefinition.builder("test.flow.todo")
        .category(MessageCategory.BUSINESS)
        .build();

    /** 场景注册表替身 */
    @Mock
    private MessageSceneRegistry messageSceneRegistry;

    /** 消息仓储替身 */
    @Mock
    private SysMessageRepository sysMessageRepository;

    /** 入队通知替身 */
    @Mock
    private ApplicationEventPublisher eventPublisher;

    /** 被测消息用例 */
    @InjectMocks
    private SysMessageService service;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(10L);
        when(messageSceneRegistry.requireScene(SCENE.code())).thenReturn(SCENE);
    }

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void sourceIdIsSavedOnTheMessage() {
        service.send(MessageSendCommandDTO.of(SCENE).bizKey("todo:1:300:todo").sourceId(300L).user(7L));

        assertThat(savedMessage().getSourceId()).isEqualTo(300L);
    }

    @Test
    void sourceIdStaysEmptyWhenNotGiven() {
        service.send(MessageSendCommandDTO.of(SCENE).bizKey("todo:1:5:timeout").user(7L));

        assertThat(savedMessage().getSourceId()).isNull();
    }

    /**
     * 取出写入仓储的消息
     *
     * @return {@link SysMessage} 写入的消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-19
     */
    private SysMessage savedMessage() {
        ArgumentCaptor<SysMessage> captor = ArgumentCaptor.forClass(SysMessage.class);
        verify(sysMessageRepository).save(captor.capture());
        return captor.getValue();
    }
}
