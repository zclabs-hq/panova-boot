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

package cn.zclabs.panova.modules.system.infrastructure.recyclebin;

import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.enums.WorkspaceType;
import cn.zclabs.panova.modules.system.api.enums.AnnouncementStatus;
import cn.zclabs.panova.modules.system.api.recyclebin.dto.RecycleBinRestoreCheckDTO;
import cn.zclabs.panova.modules.system.domain.entity.SysAnnouncement;
import cn.zclabs.panova.modules.system.domain.repository.SysAnnouncementRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 校验公告回收站处理器在平台与租户工作区的恢复前校验、恢复与物理清理行为
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class SysAnnouncementRecycleBinHandlerTest {

    /**
     * 公告仓储替身
     */
    private SysAnnouncementRepository repository;

    /**
     * 待测处理器
     */
    private SysAnnouncementRecycleBinHandler handler;

    @BeforeEach
    void setUp() {
        repository = mock(SysAnnouncementRepository.class);
        handler = new SysAnnouncementRecycleBinHandler(repository);
        WorkspaceTestSupport.bindUser(UserContext.builder()
            .userId(1L)
            .account("admin")
            .realName("平台管理员")
            .timeZone("Asia/Shanghai")
            .build());
        WorkspaceTestSupport.enter(null);
    }

    @AfterEach
    void tearDown() {
        UserContextHolder.clear();
    }

    @Test
    void supportsBothPlatformAndTenantAndRestoresDraftOnly() {
        assertThat(handler.supportedWorkspace()).isEqualTo(WorkspaceType.ALL);

        SysAnnouncement draft = new SysAnnouncement();
        draft.setId(301L);
        draft.setStatus(AnnouncementStatus.DRAFT);
        when(repository.findDeletedById(null, 301L)).thenReturn(draft);
        when(repository.restoreDeleted(isNull(), eq(301L), any(), eq(1L), eq("平台管理员"))).thenReturn(true);

        assertThat(handler.checkRestore(301L).restorable()).isTrue();
        handler.restore(301L);
        verify(repository).restoreDeleted(isNull(), eq(301L), any(), eq(1L), eq("平台管理员"));

        SysAnnouncement published = new SysAnnouncement();
        published.setId(302L);
        published.setStatus(AnnouncementStatus.PUBLISHED);
        WorkspaceTestSupport.enter(9L);
        when(repository.findDeletedById(9L, 302L)).thenReturn(published);

        RecycleBinRestoreCheckDTO rejected = handler.checkRestore(302L);
        assertThat(rejected.restorable()).isFalse();
        assertThat(rejected.messageKey()).isEqualTo("system.recycle-bin.restore.status-invalid");

        handler.purge(302L);
        verify(repository).purgeDeleted(9L, 302L);
    }
}
