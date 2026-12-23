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
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.domain.entity.SysMessage;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Duration;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 修改手动预约的发送时间：只能改到将来，状态不允许时区分不存在与不能修改
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageServiceRescheduleTest {

    /** 测试工作区 */
    private static final Long TENANT_ID = 10L;

    /** 测试消息 */
    private static final Long MESSAGE_ID = 500L;

    /** 消息仓储替身 */
    @Mock
    private SysMessageRepository sysMessageRepository;

    /** 操作日志替身 */
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLog;

    /** 被测消息用例 */
    @InjectMocks
    private SysMessageService service;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(TENANT_ID);
    }

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void futureTimeIsSavedWithinTheCurrentWorkspace() {
        Instant sendAt = Instant.now().plus(Duration.ofHours(2));
        when(sysMessageRepository.updateScheduledSendAt(TENANT_ID, MESSAGE_ID, sendAt, 0)).thenReturn(true);

        service.rescheduleMessage(MESSAGE_ID, sendAt, 0);

        verify(sysMessageRepository).updateScheduledSendAt(TENANT_ID, MESSAGE_ID, sendAt, 0);
        verify(operationLog).execute(MESSAGE_ID, null);
    }

    @Test
    void pastTimeIsRejectedBeforeWriting() {
        Instant sendAt = Instant.now().minus(Duration.ofMinutes(1));

        assertThatThrownBy(() -> service.rescheduleMessage(MESSAGE_ID, sendAt, 0))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "message.record.send-at.past");
        verify(sysMessageRepository, never()).updateScheduledSendAt(anyLong(), anyLong(), any(), any());
    }

    @Test
    void startedOrBusinessMessageCannotBeRescheduled() {
        Instant sendAt = Instant.now().plus(Duration.ofHours(1));
        when(sysMessageRepository.updateScheduledSendAt(TENANT_ID, MESSAGE_ID, sendAt, 0)).thenReturn(false);
        when(sysMessageRepository.findById(TENANT_ID, MESSAGE_ID))
            .thenReturn(SysMessage.builder().id(MESSAGE_ID).version(0).build());

        assertThatThrownBy(() -> service.rescheduleMessage(MESSAGE_ID, sendAt, 0))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "message.record.reschedule-denied");
    }

    @Test
    void missingMessageReportsNotFound() {
        Instant sendAt = Instant.now().plus(Duration.ofHours(1));
        when(sysMessageRepository.updateScheduledSendAt(eq(TENANT_ID), eq(MESSAGE_ID), any(), eq(0))).thenReturn(false);

        assertThatThrownBy(() -> service.rescheduleMessage(MESSAGE_ID, sendAt, 0))
            .isInstanceOf(BizException.class)
            .hasFieldOrPropertyWithValue("messageKey", "message.record.not-found");
    }
}
