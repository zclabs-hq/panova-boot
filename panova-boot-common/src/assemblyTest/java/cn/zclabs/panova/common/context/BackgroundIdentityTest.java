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

package cn.zclabs.panova.common.context;

import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.common.time.TimeZones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 系统任务执行前保存线程上下文，结束后恢复原值；原先未绑定的上下文会被清除
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class BackgroundIdentityTest {

    @AfterEach
    void clearHolders() {
        OriginContextHolder.clear();
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        MDC.remove(ThreadContext.TRACE_ID_MDC_KEY);
    }

    @Test
    void nestedSystemWorkDoesNotInheritInitiatorPermissions() {
        var permissions = List.of("sls:order:page");
        BackgroundIdentity.callAsInitiator(sampleUser(7L), permissions, () -> {
            assertTrue(DataScopeContextHolder.get().isScoped());
            BackgroundIdentity.runAsPlatform("nested",
                () -> assertNull(BackgroundIdentity.initiatorPermissions()));
            assertEquals(permissions, BackgroundIdentity.initiatorPermissions());
            return null;
        });
        assertNull(BackgroundIdentity.initiatorPermissions());
        assertFalse(UserContextHolder.isPresent());
    }

    @Test
    void emptyEntryClearsAllAfterSuccess() {
        assertNull(OriginContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peekSession());
        assertNull(DataScopeContextHolder.get());

        BackgroundIdentity.runInWorkspace("job-a", 9L, () -> {
            assertTrue(DataScopeContextHolder.get().isUnscoped());
            assertEquals(9L, UserContextHolder.tenantId());
        });

        assertNull(OriginContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peekSession());
        assertNull(DataScopeContextHolder.get());
    }

    /**
     * 进入任务前没有任务来源，但已绑定用户、会话和受限数据范围；任务结束后须恢复这些上下文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @Test
    void topLevelWithExistingScopedTenantUserRestoresAfterSuccess() {
        assertNull(OriginContextHolder.get());
        UserContext outerUser = sampleUser(88L).withSession(UserContext.Session.tenant(7L, 12L, 10L, 20L, null));
        DataScopeContext outerScope = DataScopeContext.scoped();
        UserContextHolder.set(outerUser);
        DataScopeContextHolder.set(outerScope);

        AtomicReference<DataScopeContext> insideScope = new AtomicReference<>();
        BackgroundIdentity.runAsPlatform("job-b", () -> {
            assertEquals("job-b", OriginContextHolder.get().jobName());
            assertTrue(DataScopeContextHolder.get().isUnscoped());
            insideScope.set(DataScopeContextHolder.get());
            assertEquals(UserContext.ofSystem().userId(), UserContextHolder.get().userId());
            assertTrue(UserContextHolder.session().isPlatform());
            assertNull(UserContextHolder.session().currentOrgId());
        });

        assertTrue(insideScope.get().isUnscoped());
        assertNull(OriginContextHolder.get());
        assertSame(outerUser, UserContextHolder.peek());
        assertSame(outerScope, DataScopeContextHolder.get());
        assertTrue(DataScopeContextHolder.get().isScoped());
    }

    @Test
    void sameTenantKeepsOuterSessionWhileOtherTenantGetsWorkspaceOnly() {
        UserContext.Session outerSession = UserContext.Session.tenant(7L, 12L, 10L, 20L, null);
        UserContextHolder.set(sampleUser(88L).withSession(outerSession));

        BackgroundIdentity.runInWorkspace("job-same", 7L, () -> {
            assertEquals(UserContext.ofSystem().userId(), UserContextHolder.userId());
            assertSame(outerSession, UserContextHolder.session());
        });
        BackgroundIdentity.runInWorkspace("job-other", 8L, () -> {
            assertEquals(8L, UserContextHolder.tenantId());
            assertNull(UserContextHolder.session().currentOrgId());
        });
    }

    @Test
    void initiatorKeepsTaskWorkspaceSession() {
        BackgroundIdentity.runInWorkspace("job-initiator", 9L, () -> BackgroundIdentity.callAsInitiator(
            sampleUser(7L), List.of("p"), () -> {
                assertEquals(7L, UserContextHolder.userId());
                assertEquals(9L, UserContextHolder.tenantId());
                return null;
            }));
    }

    /**
     * 最外层任务抛出异常后，恢复进入任务前绑定的用户、会话和受限数据范围
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @Test
    void topLevelWithExistingScopedTenantUserRestoresAfterException() {
        assertNull(OriginContextHolder.get());
        UserContext outerUser = sampleUser(3L).withSession(UserContext.Session.workspace(5L));
        DataScopeContext outerScope = DataScopeContext.scoped();
        UserContextHolder.set(outerUser);
        DataScopeContextHolder.set(outerScope);

        IllegalStateException thrown = assertThrows(IllegalStateException.class,
            () -> BackgroundIdentity.callInWorkspace("job-fail", 5L, () -> {
                assertTrue(DataScopeContextHolder.get().isUnscoped());
                throw new IllegalStateException("boom");
            }));
        assertEquals("boom", thrown.getMessage());
        assertNull(OriginContextHolder.get());
        assertSame(outerUser, UserContextHolder.peek());
        assertSame(outerScope, DataScopeContextHolder.get());
        assertTrue(DataScopeContextHolder.get().isScoped());
    }

    @Test
    void nestedJobRestoresOuterJobIdentity() {
        BackgroundIdentity.runInWorkspace("outer", 1L, () -> {
            OriginContext outer = OriginContextHolder.get();
            BackgroundIdentity.runInWorkspace("inner", 2L, () ->
                assertEquals(2L, UserContextHolder.tenantId()));
            assertSame(outer, OriginContextHolder.get());
            assertEquals(1L, UserContextHolder.tenantId());
            assertTrue(DataScopeContextHolder.get().isUnscoped());
        });
        assertNull(OriginContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peekSession());
    }

    @Test
    void blankJobNameIsRejectedWithoutTouchingContexts() {
        assertThrows(IllegalArgumentException.class, () -> BackgroundIdentity.callAsPlatform(" ", () -> 1));
        assertThrows(IllegalArgumentException.class, () -> BackgroundIdentity.callInWorkspace(null, 3L, () -> 1));
        assertNull(OriginContextHolder.get());
        assertNull(UserContextHolder.peekSession());
        assertNull(MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
    }

    @Test
    void callAsPlatformReturnsResultUnderPlatformIdentity() {
        Long tenantId = BackgroundIdentity.callAsPlatform("job-platform", UserContextHolder::tenantId);
        assertNull(tenantId);
        assertNull(UserContextHolder.peekSession());
    }

    @Test
    void jobBindsJobOriginWithNameAndRestoresOuterWebOrigin() {
        OriginContext outer = OriginContext.web();
        OriginContextHolder.set(outer);

        BackgroundIdentity.runInWorkspace("job-origin", 4L, () -> {
            assertEquals(LogSource.JOB, OriginContextHolder.get().source());
            assertEquals("job-origin", OriginContextHolder.get().jobName());
        });

        assertSame(outer, OriginContextHolder.get());
    }

    @Test
    void runAsPlatformAssignsCompactTraceIdAndClearsAfter() {
        assertNull(MDC.get("traceId"));
        BackgroundIdentity.runAsPlatform("job-trace", () -> {
            String traceId = MDC.get("traceId");
            assertNotNull(traceId);
            assertTrue(traceId.matches("^[0-9a-f]{32}$"));
        });
        assertNull(MDC.get("traceId"));
    }

    @Test
    void runInWorkspaceReplacesOuterTraceAndRestoresAfter() {
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "outer-trace");
        BackgroundIdentity.runInWorkspace("job-trace", 8L, () ->
            assertNotEquals("outer-trace", MDC.get("traceId")));
        assertEquals("outer-trace", MDC.get("traceId"));
    }

    private static UserContext sampleUser(Long userId) {
        return new UserContext(userId, "u", "n", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
