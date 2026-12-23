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

import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.job.PanovaJobContext;
import cn.zclabs.panova.modules.system.application.service.SysImpersonationSessionService;
import cn.zclabs.panova.modules.system.application.service.SysLoginSessionService;
import cn.zclabs.panova.modules.system.application.service.SysTenantService;
import cn.zclabs.panova.modules.system.domain.entity.SysTenant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 验证会话和租户任务的批量边界、失败回传及任务上下文
 *
 * @since 1.0.0 - 2026-03-22
 */
class ExpirationJobTest {

    /** 当前测试对应的任务执行上下文 */
    private PanovaJobContext jobContext;

    @BeforeEach
    void setUp() {
        I18nTestSupport.initialize();
        jobContext = new PanovaJobContext(1L, null, 1L, 1L, null, 0, 1);
        PanovaJobContext.set(jobContext);
    }

    @AfterEach
    void tearDown() {
        PanovaJobContext.clear();
    }

    @Test
    void loginExpirationStopsAfterTwentyBatches() {
        SysLoginSessionService service = mock(SysLoginSessionService.class);
        when(service.expireStaleSessions()).thenAnswer(invocation -> {
            assertEquals("login-session-expiry-reaper", OriginContextHolder.get().jobName());
            return 1;
        });

        new LoginSessionExpirationJob(service).expireSessionsOnSchedule();

        verify(service, times(20)).expireStaleSessions();
        assertEquals(PanovaJobContext.HANDLE_CODE_SUCCESS, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    @Test
    void loginExpirationReportsFailureAndRestoresContext() {
        SysLoginSessionService service = mock(SysLoginSessionService.class);
        when(service.expireStaleSessions()).thenThrow(new IllegalStateException("test failure"));

        assertThrows(IllegalStateException.class,
            () -> new LoginSessionExpirationJob(service).expireSessionsOnSchedule());

        assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    @Test
    void impersonationExpirationReportsFailureAndRestoresContext() {
        SysImpersonationSessionService service = mock(SysImpersonationSessionService.class);
        org.mockito.Mockito.doThrow(new IllegalStateException("test failure"))
            .when(service).expireTimedOutSessions();

        assertThrows(IllegalStateException.class,
            () -> new ImpersonationSessionExpirationJob(service).expireSessionsOnSchedule());

        assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }

    @Test
    void tenantExpirationContinuesAfterOneFailureButReportsFailedRun() {
        SysTenantService service = mock(SysTenantService.class);
        SysTenant first = mock(SysTenant.class);
        SysTenant second = mock(SysTenant.class);
        when(first.getId()).thenReturn(1L);
        when(second.getId()).thenReturn(2L);
        when(service.listExpiredActiveTenants()).thenReturn(List.of(first, second));
        when(service.disableExpiredTenant(1L)).thenThrow(new IllegalStateException("test failure"));
        when(service.disableExpiredTenant(2L)).thenReturn(true);

        assertThrows(IllegalStateException.class,
            () -> new TenantExpirationJob(service).disableTenantsOnSchedule());

        verify(service).disableExpiredTenant(2L);
        assertEquals(PanovaJobContext.HANDLE_CODE_FAIL, jobContext.getHandleCode());
        assertNull(OriginContextHolder.get());
    }
}
