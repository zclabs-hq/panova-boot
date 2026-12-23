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

package cn.zclabs.panova.modules.system.infrastructure.schedule;

import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.modules.system.application.service.SysRecycleBinService;
import cn.zclabs.panova.modules.system.domain.entity.SysRecycleBin;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 校验回收站到期清理任务按记录工作区切换身份执行，且单条异常不阻塞后续记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
class RecycleBinPurgeJobTest {

    /**
     * 回收站服务替身
     */
    private SysRecycleBinService service;

    /**
     * 待测定时任务
     */
    private RecycleBinPurgeJob job;

    @BeforeEach
    void setUp() {
        StaticMessageSource source = new StaticMessageSource();
        source.setUseCodeAsDefaultMessage(true);
        new I18nUtils(source);

        service = mock(SysRecycleBinService.class);
        job = new RecycleBinPurgeJob(service);
    }

    @Test
    void runsInEachRecordsWorkspaceAndContinuesOnSingleFailure() {
        SysRecycleBin platformEntry = dueEntry(1L, null);
        SysRecycleBin failingTenantEntry = dueEntry(2L, 10L);
        SysRecycleBin succeedingTenantEntry = dueEntry(3L, 20L);
        when(service.listExpiredBatch(any(), eq(0L), anyInt()))
            .thenReturn(List.of(platformEntry, failingTenantEntry, succeedingTenantEntry));

        List<Long> observedTenants = new ArrayList<>();
        when(service.purgeExpiredSingle(eq(1L), any())).thenAnswer(invocation -> {
            observedTenants.add(UserContextHolder.tenantId());
            return true;
        });
        when(service.purgeExpiredSingle(eq(2L), any())).thenAnswer(invocation -> {
            observedTenants.add(UserContextHolder.tenantId());
            throw new IllegalStateException("mock failure");
        });
        when(service.purgeExpiredSingle(eq(3L), any())).thenAnswer(invocation -> {
            observedTenants.add(UserContextHolder.tenantId());
            return true;
        });

        job.purgeExpired();

        assertThat(observedTenants).containsExactly(null, 10L, 20L);
    }

    @Test
    void doesNothingWhenNoExpiredRecordsExist() {
        when(service.listExpiredBatch(any(), anyLong(), anyInt())).thenReturn(List.of());

        job.purgeExpired();
    }

    @Test
    void advancesCursorAcrossBatchesWhenFirstBatchIsSkipped() {
        List<SysRecycleBin> firstBatch = IntStream.rangeClosed(1, 200)
            .mapToObj(id -> dueEntry((long) id, null))
            .toList();
        SysRecycleBin secondBatchEntry = dueEntry(201L, 10L);
        when(service.listExpiredBatch(any(), eq(0L), eq(200))).thenReturn(firstBatch);
        when(service.listExpiredBatch(any(), eq(200L), eq(200))).thenReturn(List.of(secondBatchEntry));
        when(service.purgeExpiredSingle(anyLong(), any())).thenReturn(false);
        when(service.purgeExpiredSingle(eq(201L), any())).thenReturn(true);

        job.purgeExpired();

        verify(service).listExpiredBatch(any(), eq(0L), eq(200));
        verify(service).listExpiredBatch(any(), eq(200L), eq(200));
        verify(service).purgeExpiredSingle(eq(201L), any());
    }

    private static SysRecycleBin dueEntry(Long id, Long tenantId) {
        SysRecycleBin entry = new SysRecycleBin();
        entry.setId(id);
        entry.setTenantId(tenantId);
        entry.setBizType("system.announcement");
        entry.setBizId(id + 100);
        return entry;
    }
}
