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

import cn.zclabs.panova.common.enums.MessageChannel;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.ReceiverRuleMode;
import cn.zclabs.panova.common.enums.ReceiverRuleType;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementReadRequirement;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.application.dto.announcement.SysAnnouncementReaderQueryDTO;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementStatsVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserContextVO;
import cn.zclabs.panova.modules.system.controller.vo.user.SysUserVO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.entity.SysMessageDelivery;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneChannelState;
import cn.zclabs.panova.modules.system.domain.model.MessageSceneRuntime;
import cn.zclabs.panova.modules.system.domain.repository.SysAnnouncementRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageDeliveryRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysMessageRepository;
import cn.zclabs.panova.modules.system.domain.repository.SysUserRepository;
import cn.zclabs.panova.modules.system.domain.valueobject.MessageReceiverRule;
import cn.zclabs.panova.modules.system.infrastructure.message.scene.SysNoticeMessageSceneProvider;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Answers;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.support.StaticMessageSource;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.LongStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 阅读统计的合并查询、筛选分页、历史阅读记录的统计范围和全量导出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@ExtendWith(MockitoExtension.class)
class SysAnnouncementStatsTest {
    @Mock(answer = Answers.RETURNS_MOCKS)
    private OperationLogRecorder operationLogRecorder;

    /** 公告所在租户 */
    private static final Long TENANT = 7L;
    /** 公告 ID */
    private static final Long ANNOUNCEMENT = 10L;
    /** 公告对应的发布消息 */
    private static final Long MESSAGE = 20L;
    /** 已读和已回执时间，早于测试用的截止时间 */
    private static final Instant READ_AT = Instant.parse("2026-01-02T00:00:00Z");

    @Mock
    private SysAnnouncementRepository announcements;
    @Mock
    private SysMessageDeliveryRepository deliveries;
    @Mock
    private SysMessageRepository messages;
    @Mock
    private SysUserRepository users;
    @Mock
    private SysMessageSceneService scenes;
    @InjectMocks
    private SysAnnouncementService service;

    /** 每次测试使用独立公告，避免可见范围缓存互相影响 */
    private SysAnnouncement announcement;
    /** 当前有效成员，可按场景扩充 */
    private final List<Long> currentIds = new ArrayList<>();
    /** 已生成的阅读记录，包含一个历史人员 */
    private final List<SysMessageDelivery> records = new ArrayList<>();

    @BeforeEach
    void setUp() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        new I18nUtils(source);
        WorkspaceTestSupport.enter(TENANT);
        currentIds.addAll(List.of(1L, 2L, 3L, 4L));
        records.addAll(List.of(reader(1L, true), reader(2L, false), reader(9L, false)));
        announcement = new SysAnnouncement();
        announcement.setId(ANNOUNCEMENT);
        announcement.setTenantId(TENANT);
        announcement.setMessageId(MESSAGE);
        announcement.setStatus(AnnouncementStatus.WITHDRAWN);
        announcement.setReadRequirement(AnnouncementReadRequirement.NONE);
        announcement.setReceiverScope(List.of(MessageReceiverRule.ofIds(ReceiverRuleMode.INCLUDE, ReceiverRuleType.ALL,
            null, null)));
        lenient().when(announcements.findById(TENANT, ANNOUNCEMENT)).thenReturn(announcement);
        lenient().when(deliveries.findAnnouncementRows(MESSAGE)).thenReturn(records);
        lenient().when(users.findActiveWorkspaceMembers(TENANT)).thenAnswer(_ -> currentIds.stream().map(id -> {
            SysUserContextVO.LeaderCandidate user = new SysUserContextVO.LeaderCandidate();
            user.setId(id);
            return user;
        }).toList());
        lenient().when(users.findVOMapByIds(anyCollection())).thenAnswer(invocation -> {
            Collection<Long> ids = invocation.getArgument(0);
            return ids.stream().map(SysAnnouncementStatsTest::user).collect(Collectors.toMap(SysUserVO::getId, Function.identity()));
        });
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void pagesBeforeLoadingProfilesAndKeepsWholeAudienceCounts() {
        currentIds.clear();
        currentIds.addAll(LongStream.rangeClosed(1, 31).boxed().toList());
        records.removeLast();
        records.add(reader(90L, false));
        SysAnnouncementReaderQueryDTO query = currentQuery();
        query.setPageNo(2);
        query.setPageSize(10);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, query);
        assertEquals(31, stats.audienceCount());
        assertEquals(2, stats.readCount());
        assertEquals(1, stats.historyCount());
        assertEquals(31, stats.readers().total());
        List<Long> expected = LongStream.rangeClosed(11, 20).boxed().toList();
        assertEquals(expected, stats.readers().data().stream().map(SysAnnouncementStatsVO.Reader::userId).toList());
        verify(deliveries).findAnnouncementRows(MESSAGE);
        verify(users).findActiveWorkspaceMembers(TENANT);
        verify(users).findVOMapByIds(expected);
        verify(users, never()).findIdsByKeyword(anyString());
    }

    @Test
    void searchesOnlyWithinTheAnnouncementAudience() {
        when(users.findIdsByKeyword("alice")).thenReturn(List.of(2L, 999L));
        SysAnnouncementReaderQueryDTO query = currentQuery();
        query.setKeyword(" alice ");
        query.setRead(true);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, query);
        assertEquals(4, stats.audienceCount());
        assertEquals(2, stats.readCount());
        assertEquals(1, stats.readers().total());
        assertEquals(2L, stats.readers().data().getFirst().userId());
        assertEquals("user2", stats.readers().data().getFirst().account());
        verify(users).findVOMapByIds(List.of(2L));
    }

    @Test
    void filtersUnreadWithoutChangingReadCounts() {
        SysAnnouncementReaderQueryDTO query = currentQuery();
        query.setRead(false);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, query);
        assertEquals(2, stats.readCount());
        assertEquals(List.of(3L, 4L), stats.readers().data().stream().map(SysAnnouncementStatsVO.Reader::userId).toList());
    }

    @Test
    void keepsHistoryAndDeletedUserFallbackSeparateFromCurrentCounts() {
        when(users.findVOMapByIds(List.of(9L))).thenReturn(Map.of());
        SysAnnouncementReaderQueryDTO query = new SysAnnouncementReaderQueryDTO();
        query.setCurrent(false);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, query);
        assertEquals(4, stats.audienceCount());
        assertEquals(2, stats.readCount());
        assertEquals(1, stats.readers().total());
        assertEquals("9", stats.readers().data().getFirst().userName());
        assertFalse(stats.readers().data().getFirst().current());
    }

    @Test
    void filtersPendingReceiptsAndOverdueReaders() {
        announcement.setReadRequirement(AnnouncementReadRequirement.RECEIPT);
        announcement.setReceiptDeadline(Instant.parse("2026-01-03T00:00:00Z"));
        SysAnnouncementReaderQueryDTO query = currentQuery();
        query.setReceipt(false);
        query.setOverdue(true);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, query);
        assertEquals(1, stats.receiptCount());
        assertEquals(3, stats.overdueCount());
        assertEquals(List.of(2L, 3L, 4L), stats.readers().data().stream().map(SysAnnouncementStatsVO.Reader::userId).toList());
    }

    @Test
    void doesNotTreatOrdinaryAnnouncementsAsPendingReceipts() {
        SysAnnouncementReaderQueryDTO query = currentQuery();
        query.setReceipt(false);
        assertEquals(0, service.getStats(ANNOUNCEMENT, query).readers().total());
        verify(users, never()).findVOMapByIds(anyCollection());
    }

    @Test
    void capsPageSizeAndClampsAnOutOfRangePage() {
        SysAnnouncementReaderQueryDTO query = currentQuery();
        query.setPageSize(10000);
        assertEquals(200, service.getStats(ANNOUNCEMENT, query).readers().pageSize());
        query.setPageSize(2);
        query.setPageNo(Integer.MAX_VALUE);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, query);
        assertEquals(2, stats.readers().pageNo());
        assertEquals(List.of(3L, 4L), stats.readers().data().stream().map(SysAnnouncementStatsVO.Reader::userId).toList());
    }

    @Test
    void exportsEveryoneBeyondTheInteractivePageLimit() {
        currentIds.clear();
        currentIds.addAll(LongStream.rangeClosed(1, 230).boxed().toList());
        String csv = new String(service.exportStats(ANNOUNCEMENT), StandardCharsets.UTF_8);
        assertEquals(231, csv.lines().count());
        verify(users).findVOMapByIds(currentIds);
        verify(scenes, never()).getRuntimeScene(anyString());
    }

    @Test
    void includesOnlyUsableReminderChannelsInTheSameResponse() {
        announcement.setStatus(AnnouncementStatus.PUBLISHED);
        announcement.setPublishedAt(READ_AT);
        MessageSceneRuntime scene = new MessageSceneRuntime(true,
            List.of(new MessageSceneChannelState(MessageChannel.IN_APP, null, true),
                new MessageSceneChannelState(MessageChannel.EMAIL, "mail", false)));
        when(scenes.getRuntimeScene(SysNoticeMessageSceneProvider.ANNOUNCEMENT_REMIND.code())).thenReturn(scene);
        assertEquals(List.of(MessageChannel.IN_APP), service.getStats(ANNOUNCEMENT, currentQuery()).remindChannels());
        verify(scenes).getRuntimeScene(SysNoticeMessageSceneProvider.ANNOUNCEMENT_REMIND.code());
    }

    @Test
    void lockedAudienceKeepsThePublishSnapshotBoundary() {
        announcement.setLockReceiver(true);
        SysAnnouncementStatsVO stats = service.getStats(ANNOUNCEMENT, currentQuery());
        assertEquals(2, stats.audienceCount());
        assertEquals(3, stats.lockedCount());
        assertEquals(1, stats.historyCount());
        assertEquals(2, stats.readers().total());
    }

    @Test
    void rejectsAnotherWorkspaceBeforeReadingTheRoster() {
        WorkspaceTestSupport.enter(99L);
        assertThrows(BizException.class, () -> service.getStats(ANNOUNCEMENT, currentQuery()));
        verify(deliveries, never()).findAnnouncementRows(anyLong());
        verify(users, never()).findVOMapByIds(anyCollection());
    }

    /**
     * 当前应读人员的默认查询
     * @return {@link SysAnnouncementReaderQueryDTO} 默认第一页
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static SysAnnouncementReaderQueryDTO currentQuery() {
        SysAnnouncementReaderQueryDTO query = new SysAnnouncementReaderQueryDTO();
        query.setCurrent(true);
        return query;
    }

    /**
     * 构造一条阅读记录
     * @param userId 用户 ID
     * @param receipt 是否已回执
     * @return {@link SysMessageDelivery} 个人阅读记录
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static SysMessageDelivery reader(long userId, boolean receipt) {
        SysMessageDelivery row = new SysMessageDelivery();
        row.setUserId(userId);
        row.setReadAt(READ_AT);
        row.setReceiptAt(receipt ? READ_AT : null);
        return row;
    }

    /**
     * 生成带账号和姓名的用户
     * @param id 用户 ID
     * @return {@link SysUserVO} 展示资料
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-26
     */
    private static SysUserVO user(Long id) {
        return SysUserVO.builder().id(id).account("user%d".formatted(id)).realName("成员%d".formatted(id)).build();
    }
}
