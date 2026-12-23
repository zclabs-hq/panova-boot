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

import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.file.dto.FileContentDTO;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssembler;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssemblerImpl;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxVO;
import cn.zclabs.panova.modules.system.domain.entity.SysFile;
import cn.zclabs.panova.modules.system.domain.event.MessageInboxChangedEvent;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDO;
import cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject.SysMessageDeliveryDO;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.Spy;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.support.StaticMessageSource;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

/**
 * 站内信附件随详情批量读取，下载按收件人和工作区授权
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageInboxAttachmentTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    /** 保留服务端已记录的首次阅读时间 */
    private static final Instant READ_AT = Instant.parse("2026-10-14T02:00:00Z");

    /** 收件箱查询替身 */
    @Mock
    private SysMessageDeliveryRepository repository;

    /** 内部文件读取替身 */
    @Mock
    private SysFileService files;

    /** 已读变化通知替身 */
    @Mock
    private ApplicationEventPublisher events;

    /** 被测消息用例 */
    @InjectMocks
    private SysMessageDeliveryService service;

    /** 实际使用的投递转换器，同时注入被测用例 */
    @Spy
    private SysMessageDeliveryAssembler assembler = new SysMessageDeliveryAssemblerImpl();

    @BeforeEach
    void setUp() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);
        WorkspaceTestSupport.enter(10L);
        WorkspaceTestSupport.bindUser(new UserContext(7L, "reader", "收件人", null, null, List.of(), List.of(), List.of(),
            null, null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), "Asia/Shanghai", null, null));
    }

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void detailReturnsAttachmentMetadataInOneBatchAndPreservesMessageFields() {
        SysMessageInboxVO message = inbox(READ_AT, List.of(2L, 1L, 3L));
        when(repository.findInboxVO(10L, 7L, 100L)).thenReturn(message);
        when(files.getInternalFileMap(List.of(2L, 1L, 3L), 10L))
            .thenReturn(Map.of(1L, file(1L, "first.pdf"), 2L, file(2L, "second.pdf")));

        SysMessageInboxVO result = service.getInboxMessage(100L);

        assertThat(result).usingRecursiveComparison().ignoringFields("attachments").isEqualTo(message);
        assertThat(result.attachments()).containsExactly(
            new SysMessageInboxVO.Attachment(2L, "second.pdf", 1024L, true),
            new SysMessageInboxVO.Attachment(1L, "first.pdf", 1024L, true),
            new SysMessageInboxVO.Attachment(3L, null, null, false));
        verify(files).getInternalFileMap(List.of(2L, 1L, 3L), 10L);
        verifyNoMoreInteractions(files);
        verify(repository, never()).updateInboxRead(any(), any(), any(), any());
        verifyNoInteractions(events);
    }

    @Test
    void detailWithoutAttachmentsSkipsFileReads() {
        when(repository.findInboxVO(10L, 7L, 100L)).thenReturn(inbox(READ_AT, List.of()));

        assertThat(service.getInboxMessage(100L).attachments()).isEmpty();

        verifyNoInteractions(files);
    }

    @Test
    void firstOpenStillMarksReadAndReturnsThePersistedReadTime() {
        when(repository.findInboxVO(10L, 7L, 100L))
            .thenReturn(inbox(null, List.of(1L)), inbox(READ_AT, List.of(1L)));
        when(repository.updateInboxRead(eq(10L), eq(7L), eq(100L), any())).thenReturn(true);
        when(files.getInternalFileMap(List.of(1L), 10L)).thenReturn(Map.of(1L, file(1L, "first.pdf")));

        SysMessageInboxVO result = service.getInboxMessage(100L);

        assertThat(result.readAt()).isEqualTo(READ_AT);
        assertThat(result.attachments()).hasSize(1);
        verify(events).publishEvent(any(MessageInboxChangedEvent.class));
        verify(files).getInternalFileMap(List.of(1L), 10L);
        verifyNoMoreInteractions(files);
    }

    @Test
    void concurrentOpenUsesTheWinningReadTimeWithoutRepeatingTheEvent() {
        when(repository.findInboxVO(10L, 7L, 100L))
            .thenReturn(inbox(null, List.of()), inbox(READ_AT, List.of()));

        assertThat(service.getInboxMessage(100L).readAt()).isEqualTo(READ_AT);

        verifyNoInteractions(events, files);
    }

    @Test
    void invisibleMessageCannotReadMetadataOrDownloadFiles() {
        assertThatThrownBy(() -> service.getInboxMessage(100L)).isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("message.inbox.not-found");
        assertThatThrownBy(() -> service.getInboxAttachmentContent(100L, 1L)).isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("message.inbox.not-found");

        verifyNoInteractions(files, events);
        verify(repository, never()).updateInboxRead(any(), any(), any(), any());
    }

    @Test
    void switchingWorkspaceCannotReuseThePreviousInboxAccess() {
        WorkspaceTestSupport.enter(20L);

        assertThatThrownBy(() -> service.getInboxAttachmentContent(100L, 1L)).isInstanceOf(BizException.class);

        verify(repository).findInboxVO(20L, 7L, 100L);
        verifyNoInteractions(files);
    }

    @Test
    void fileOutsideTheMessageIsRejectedBeforeFileLookup() {
        when(repository.findInboxVO(10L, 7L, 100L)).thenReturn(inbox(null, List.of(1L)));

        assertThatThrownBy(() -> service.getInboxAttachmentContent(100L, 99L)).isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("message.attachment.unavailable");

        verifyNoInteractions(files, events);
    }

    @Test
    void missingOrUnavailableAttachmentIsRejectedWithoutOpeningStorage() {
        when(repository.findInboxVO(10L, 7L, 100L)).thenReturn(inbox(READ_AT, List.of(1L)));

        assertThatThrownBy(() -> service.getInboxAttachmentContent(100L, 1L)).isInstanceOf(BizException.class)
            .extracting("messageKey").isEqualTo("message.attachment.unavailable");

        verify(files).getInternalFile(1L, 10L);
        verify(files, never()).openInternal(any());
    }

    @Test
    void downloadReusesInternalStorageWithoutChangingUnreadState() {
        SysFile file = file(1L, "first.pdf");
        FileContentDTO content = mock(FileContentDTO.class);
        when(repository.findInboxVO(10L, 7L, 100L)).thenReturn(inbox(null, List.of(1L)));
        when(files.getInternalFile(1L, 10L)).thenReturn(file);
        when(files.openInternal(file)).thenReturn(content);

        assertThat(service.getInboxAttachmentContent(100L, 1L)).isSameAs(content);

        verify(repository, never()).updateInboxRead(any(), any(), any(), any());
        verifyNoInteractions(events);
        verify(files, never()).getInternalFileMap(any(), any());
    }

    @Test
    void platformDetailReadsOnlyPlatformFiles() {
        WorkspaceTestSupport.enter(null);
        when(repository.findInboxVO(null, 7L, 100L)).thenReturn(inbox(READ_AT, List.of(1L)));
        when(files.getInternalFileMap(List.of(1L), null)).thenReturn(Map.of());

        assertThat(service.getInboxMessage(100L).attachments())
            .containsExactly(new SysMessageInboxVO.Attachment(1L, null, null, false));

        verify(files).getInternalFileMap(List.of(1L), null);
    }

    @Test
    void listDoesNotLoadAttachmentsAndDetailReusesTheParentMessageReferences() {
        SysMessageDO message = new SysMessageDO();
        message.setAttachmentFileIds("[2,1,2]");
        SysMessageDeliveryDO delivery = new SysMessageDeliveryDO();
        delivery.setContent("正文");

        SysMessageInboxVO pageRow = assembler.toInboxVO(delivery, message);
        SysMessageInboxVO detail = assembler.toInboxDetailVO(delivery, message);

        assertThat(pageRow.attachments()).isNull();
        assertThat(pageRow.content()).isNull();
        assertThat(detail.content()).isEqualTo("正文");
        assertThat(detail.attachments()).extracting(SysMessageInboxVO.Attachment::id).containsExactly(2L, 1L);
        assertThat(assembler.toInboxDetailVO(delivery, null).attachments()).isEmpty();
    }

    private SysMessageInboxVO inbox(Instant readAt, List<Long> fileIds) {
        return new SysMessageInboxVO(100L, "BUSINESS", "test.message", "SYSTEM", "NORMAL", "附件通知", "摘要",
            "正文", "/dashboard", Map.of("id", "200"), readAt, READ_AT.minusSeconds(60), fileIds.stream()
                .map(id -> new SysMessageInboxVO.Attachment(id, null, null, false)).toList());
    }

    private SysFile file(Long id, String name) {
        return SysFile.builder().id(id).tenantId(10L).originalName(name).mimeType("application/pdf")
            .sizeBytes(1024L).deleted(0).build();
    }
}
