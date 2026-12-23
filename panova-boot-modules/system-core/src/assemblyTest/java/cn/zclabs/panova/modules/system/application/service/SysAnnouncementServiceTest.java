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

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementReadRequirement;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.api.enums.MessagePriority;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementSaveDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementSaveResultVO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.repository.SysAnnouncementRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageHtmlSanitizer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 公告的整行写回和按 ID 读取可见公告
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@ExtendWith(MockitoExtension.class)
class SysAnnouncementServiceTest {

    /** 公告所在租户 */
    private static final Long TENANT = 7L;
    /** 公告 ID */
    private static final Long ANNOUNCEMENT = 10L;

    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;
    @Mock
    private SysAnnouncementRepository announcements;
    @Mock
    private SysMessageDeliveryRepository deliveries;
    @Mock
    private SysUserRepository users;
    @Mock
    private SysRecycleBinService sysRecycleBinService;
    @Mock
    private SysFileService sysFileService;
    @Mock
    private SysMessageSceneService sysMessageSceneService;
    @Mock
    private MessageHtmlSanitizer messageHtmlSanitizer;
    @InjectMocks
    private SysAnnouncementService service;

    /** 每次测试使用独立公告，避免可见范围缓存互相影响 */
    private SysAnnouncement announcement;

    @BeforeEach
    void setUp() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        new I18nUtils(source);
        WorkspaceTestSupport.bindUser(UserContext.ofSystem());
        WorkspaceTestSupport.enter(TENANT);
        announcement = new SysAnnouncement();
        announcement.setId(ANNOUNCEMENT);
        announcement.setTenantId(TENANT);
        announcement.setVersion(3);
        announcement.setReadRequirement(AnnouncementReadRequirement.NONE);
        announcement.setReceiverScope(List.of(MessageReceiverRule.ofIds(ReceiverRuleMode.INCLUDE, ReceiverRuleType.ALL,
            null, null)));
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void cancelScheduleConditionallyUpdatesBySourceStatusAndVersion() {
        givenScheduled();
        when(announcements.updateCancelSchedule(TENANT, ANNOUNCEMENT, 3)).thenReturn(true);

        service.cancelSchedule(ANNOUNCEMENT, 3);

        verify(announcements).updateCancelSchedule(TENANT, ANNOUNCEMENT, 3);
    }

    @Test
    void lifecycleWriteReportsConcurrentUpdateWhenNoRowChanged() {
        givenScheduled();
        when(announcements.updateCancelSchedule(TENANT, ANNOUNCEMENT, 3)).thenReturn(false);

        BizException ex = assertThrows(BizException.class, () -> service.cancelSchedule(ANNOUNCEMENT, 3));

        assertEquals(ResultCode.CONCURRENT_UPDATE.getCode(), ex.getCode());
    }

    @Test
    void boardActionReadsOnlyTheRequestedAnnouncement() {
        when(announcements.findLiveInWorkspaceById(eq(TENANT), eq(ANNOUNCEMENT), any())).thenReturn(announcement);
        Long userId = UserContext.ofSystem().userId();
        when(users.findActiveWorkspaceMemberIds(TENANT, List.of(userId))).thenReturn(List.of(userId));

        // 公告可见后才会检查回执要求，不需要回执说明已通过可见判断
        BizException ex = assertThrows(BizException.class, () -> service.receipt(ANNOUNCEMENT));

        assertEquals("message.announcement.receipt.not-required", ex.getMessageKey());
        verify(announcements, never()).findLiveInWorkspace(any(), any());
    }

    @Test
    void boardActionRejectsAnnouncementOutsideWorkspace() {
        when(announcements.findLiveInWorkspaceById(eq(TENANT), anyLong(), any())).thenReturn(null);

        BizException ex = assertThrows(BizException.class, () -> service.receipt(ANNOUNCEMENT));

        assertEquals(ResultCode.NOT_FOUND.getCode(), ex.getCode());
        assertEquals("message.announcement.unavailable", ex.getMessageKey());
        verify(deliveries, never()).findAnnouncementRows(any(), any());
    }

    @Test
    void removeDraftRecordsRecycleBinEntry() {
        announcement.setStatus(AnnouncementStatus.DRAFT);
        announcement.setTitle("测试草稿公告");
        when(announcements.findById(TENANT, ANNOUNCEMENT)).thenReturn(announcement);
        when(announcements.removeDraft(TENANT, ANNOUNCEMENT, 3)).thenReturn(true);

        service.remove(ANNOUNCEMENT, 3);

        verify(announcements).removeDraft(TENANT, ANNOUNCEMENT, 3);
        verify(sysRecycleBinService).record(any());
    }

    @Test
    void removeRejectsStaleVersionWithoutDeletingOrRecordingRecycleBin() {
        announcement.setStatus(AnnouncementStatus.DRAFT);
        when(announcements.findById(TENANT, ANNOUNCEMENT)).thenReturn(announcement);

        BizException ex = assertThrows(BizException.class, () -> service.remove(ANNOUNCEMENT, 2));

        assertEquals(ResultCode.CONCURRENT_UPDATE.getCode(), ex.getCode());
        verify(announcements, never()).removeDraft(anyLong(), anyLong(), any());
        verify(sysRecycleBinService, never()).record(any());
    }

    @Test
    void createReturnsSavedIdAndFilledVersion() {
        SysAnnouncementSaveDTO dto = draftCreateDTO();
        when(messageHtmlSanitizer.sanitize(dto.content())).thenReturn(dto.content());
        when(sysFileService.getInternalFileMap(List.of(), TENANT)).thenReturn(Map.of());
        doAnswer(invocation -> {
            SysAnnouncement saved = invocation.getArgument(0);
            saved.setId(ANNOUNCEMENT);
            saved.setVersion(0);
            return null;
        }).when(announcements).save(any(SysAnnouncement.class));

        SysAnnouncementSaveResultVO result = service.create(dto);

        assertEquals(ANNOUNCEMENT, result.id());
        assertEquals(0, result.version());
    }

    @Test
    void createDefaultsVersionToZeroWhenSaveDoesNotBackfill() {
        SysAnnouncementSaveDTO dto = draftCreateDTO();
        when(messageHtmlSanitizer.sanitize(dto.content())).thenReturn(dto.content());
        when(sysFileService.getInternalFileMap(List.of(), TENANT)).thenReturn(Map.of());
        doAnswer(invocation -> {
            SysAnnouncement saved = invocation.getArgument(0);
            saved.setId(ANNOUNCEMENT);
            return null;
        }).when(announcements).save(any(SysAnnouncement.class));

        SysAnnouncementSaveResultVO result = service.create(dto);

        assertEquals(ANNOUNCEMENT, result.id());
        assertEquals(0, result.version());
    }

    private static SysAnnouncementSaveDTO draftCreateDTO() {
        return new SysAnnouncementSaveDTO("测试公告", null, null, MessagePriority.NORMAL, null, null,
            "<p>正文</p>", List.of(),
            List.of(new SysAnnouncementSaveDTO.Scope(ReceiverRuleMode.INCLUDE, ReceiverRuleType.ALL, null, null)),
            false, null, null, null, AnnouncementReadRequirement.NONE, null, null, false, null, List.of(), null, null,
            null);
    }

    /**
     * 当前工作区自己的预约公告
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private void givenScheduled() {
        announcement.setStatus(AnnouncementStatus.SCHEDULED);
        announcement.setPublishError("上次发布失败");
        when(announcements.findById(TENANT, ANNOUNCEMENT)).thenReturn(announcement);
    }
}
