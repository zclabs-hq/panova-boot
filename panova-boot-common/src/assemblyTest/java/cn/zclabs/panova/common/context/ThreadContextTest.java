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
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 验证线程上下文的捕获、空值清理和工作线程原值恢复
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class ThreadContextTest {

    @AfterEach
    void clearHolders() {
        UserContextHolder.clear();
        DataScopeContextHolder.clear();
        OriginContextHolder.clear();
        BackgroundIdentity.clearInitiatorPermissions();
        MDC.remove(ThreadContext.TRACE_ID_MDC_KEY);
    }

    @Test
    void captureRestoreRoundTripKeepsSameInstances() {
        String traceId = "trace-a";
        UserContext user = sampleUser(11L).withSession(UserContext.Session.workspace(7L));
        DataScopeContext scope = DataScopeContext.scoped();
        OriginContext origin = bindOrigin();
        List<String> permissions = List.of("sys:user:export");

        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, traceId);
        UserContextHolder.set(user);
        DataScopeContextHolder.set(scope);
        BackgroundIdentity.restoreInitiatorPermissions(permissions);

        ThreadContext threadContext = ThreadContext.capture();
        ThreadContext.clearAll();
        threadContext.restore();

        assertEquals(traceId, MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
        assertSame(user, UserContextHolder.peek());
        assertEquals(7L, UserContextHolder.tenantId());
        assertSame(scope, DataScopeContextHolder.get());
        assertSame(origin, OriginContextHolder.get());
        assertSame(permissions, BackgroundIdentity.initiatorPermissions());
        assertEquals(LogSource.WEB, OriginContextHolder.get().source());
    }

    @Test
    void initiatorPermissionsTravelToWorkerThreadAndAreCleared() throws Exception {
        UserContextHolder.set(sampleUser(11L).withSession(UserContext.Session.workspace(7L)));
        BackgroundIdentity.restoreInitiatorPermissions(List.of("sales:order:import"));
        ThreadContext captured = ThreadContext.capture();
        AtomicReference<List<String>> seen = new AtomicReference<>();
        AtomicReference<List<String>> afterClear = new AtomicReference<>(List.of("not-cleared"));

        Thread worker = new Thread(() -> {
            captured.restore();
            seen.set(BackgroundIdentity.initiatorPermissions());
            ThreadContext.clearAll();
            afterClear.set(BackgroundIdentity.initiatorPermissions());
        });
        worker.start();
        worker.join();

        assertEquals(List.of("sales:order:import"), seen.get());
        assertNull(afterClear.get());
    }

    @Test
    void emptyContextRestoreClearsBoundThread() {
        ThreadContext empty = ThreadContext.capture();
        assertNull(empty.traceId());
        assertNull(empty.userContext());
        assertNull(empty.dataScopeContext());
        assertNull(empty.originContext());
        assertNull(empty.initiatorPermissions());

        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "trace-b");
        WorkspaceTestSupport.bindUser(sampleUser(2L));
        WorkspaceTestSupport.enter(3L);
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        BackgroundIdentity.restoreInitiatorPermissions(List.of("p"));
        bindOrigin();

        empty.restore();

        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peekSession());
        assertNull(DataScopeContextHolder.get());
        assertNull(OriginContextHolder.get());
        assertNull(BackgroundIdentity.initiatorPermissions());
        assertNull(MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
    }

    @Test
    void clearAllRemovesHoldersAndTraceId() {
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "trace-c");
        WorkspaceTestSupport.bindUser(sampleUser(4L));
        WorkspaceTestSupport.enter(5L);
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        bindOrigin();

        ThreadContext.clearAll();

        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peekSession());
        assertNull(DataScopeContextHolder.get());
        assertNull(OriginContextHolder.get());
        assertNull(MDC.get("traceId"));
    }

    @Test
    void restoreThenBackupRestoreReturnsWorkerOriginals() {
        UserContext workerUser = sampleUser(21L).withSession(UserContext.Session.workspace(21L));
        DataScopeContext workerScope = DataScopeContext.unscoped();
        OriginContext workerOrigin = bindOrigin();
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "worker-trace");
        UserContextHolder.set(workerUser);
        DataScopeContextHolder.set(workerScope);

        ThreadContext backup = ThreadContext.capture();

        UserContext submitUser = sampleUser(31L).withSession(UserContext.Session.workspace(31L));
        DataScopeContext submitScope = DataScopeContext.scoped();
        OriginContext submitOrigin = OriginContext.job("submit");
        List<String> submitPermissions = List.of("submit:perm");

        ThreadContext submittedContext =
            new ThreadContext("submit-trace", submitUser, submitScope, submitOrigin, submitPermissions);

        submittedContext.restore();
        assertEquals("submit-trace", MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
        assertSame(submitUser, UserContextHolder.peek());
        assertEquals(31L, UserContextHolder.tenantId());
        assertSame(submitPermissions, BackgroundIdentity.initiatorPermissions());
        assertSame(submitScope, DataScopeContextHolder.get());
        assertSame(submitOrigin, OriginContextHolder.get());

        backup.restore();
        assertEquals("worker-trace", MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
        assertSame(workerUser, UserContextHolder.peek());
        assertEquals(21L, UserContextHolder.tenantId());
        assertNull(BackgroundIdentity.initiatorPermissions());
        assertSame(workerScope, DataScopeContextHolder.get());
        assertSame(workerOrigin, OriginContextHolder.get());
    }

    private static OriginContext bindOrigin() {
        OriginContext context = OriginContext.web();
        OriginContextHolder.set(context);
        return context;
    }

    private static UserContext sampleUser(Long userId) {
        return new UserContext(userId, "u", "n", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
