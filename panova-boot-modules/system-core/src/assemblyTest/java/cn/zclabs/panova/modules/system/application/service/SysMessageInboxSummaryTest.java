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
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.OperationLogRecorder;
import cn.zclabs.panova.modules.system.api.message.spi.MessageTodoCountProvider;
import cn.zclabs.panova.modules.system.application.assembler.SysMessageDeliveryAssembler;
import cn.zclabs.panova.modules.system.controller.vo.announcement.SysAnnouncementNoticeVO;
import cn.zclabs.panova.modules.system.controller.vo.message.SysMessageInboxSummaryVO;
import cn.zclabs.panova.modules.system.domain.repository.*;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageAddressCipher;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageChannelRegistry;
import cn.zclabs.panova.modules.system.infrastructure.message.MessageInboxPushManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * 我的消息概况：未读数、公告提醒、待办数和进行中的任务数由一次查询返回，各项按当前用户和工作区统计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-19
 */
@ExtendWith(MockitoExtension.class)
class SysMessageInboxSummaryTest {

    /** 测试工作区 */
    private static final Long TENANT = 10L;

    /** 测试用户 */
    private static final Long USER = 7L;

    /** 投递仓储替身 */
    @Mock
    private SysMessageDeliveryRepository repository;

    /** 任务仓储替身 */
    @Mock
    private SysTaskRepository taskRepository;

    /** 公告服务替身 */
    @Mock
    private SysAnnouncementService announcementService;

    /** 待办数扩展替身 */
    @Mock
    private MessageTodoCountProvider todoCountProvider;

    @BeforeEach
    void setUp() {
        WorkspaceTestSupport.enter(TENANT);
        WorkspaceTestSupport.bindUser(new UserContext(USER, "user", "user", null, null, List.of(), List.of(), List.of(), null,
            null, List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
    }

    @AfterEach
    void clear() {
        UserContextHolder.clear();
    }

    @Test
    void summaryCombinesUnreadTodoAndActiveTasksOfCurrentWorkspace() {
        when(repository.findInboxUnreadCount(TENANT, USER)).thenReturn(2L);
        when(announcementService.getNotice()).thenReturn(SysAnnouncementNoticeVO.builder()
            .unread(1).popups(List.of()).banners(List.of()).build());
        when(todoCountProvider.countTodo()).thenReturn(3L);
        when(taskRepository.countOwnerActive(TENANT, USER)).thenReturn(4L);

        SysMessageInboxSummaryVO summary = service(List.of(todoCountProvider, () -> 2L)).getInboxSummary();

        assertThat(summary.message()).isEqualTo(2);
        assertThat(summary.announcement()).isEqualTo(1);
        assertThat(summary.todo()).isEqualTo(5);
        assertThat(summary.activeTasks()).isEqualTo(4);
    }

    @Test
    void summaryReturnsZeroTodoWhenNoProviderRegistered() {
        when(repository.findInboxUnreadCount(TENANT, USER)).thenReturn(2L);
        when(announcementService.getNotice()).thenReturn(SysAnnouncementNoticeVO.builder()
            .unread(1).popups(List.of()).banners(List.of()).build());
        when(taskRepository.countOwnerActive(TENANT, USER)).thenReturn(4L);

        SysMessageInboxSummaryVO summary = service(List.of()).getInboxSummary();

        assertThat(summary.todo()).isZero();
    }

    private SysMessageDeliveryService service(List<MessageTodoCountProvider> providers) {
        return new SysMessageDeliveryService(
            mock(SysMessageChannelRepository.class),
            repository,
            mock(SysMessageRepository.class),
            taskRepository,
            mock(SysUserRepository.class),
            announcementService,
            mock(SysFileService.class),
            mock(SysMessageSceneService.class),
            mock(SysMessageService.class),
            mock(SysSettingValueService.class),
            mock(SysTenantQuotaService.class),
            providers,
            mock(MessageChannelRegistry.class),
            mock(ApplicationEventPublisher.class),
            mock(MessageAddressCipher.class),
            mock(TransactionTemplate.class),
            mock(SysMessageDeliveryAssembler.class),
            mock(OperationLogRecorder.class),
            mock(MessageInboxPushManager.class));
    }
}
