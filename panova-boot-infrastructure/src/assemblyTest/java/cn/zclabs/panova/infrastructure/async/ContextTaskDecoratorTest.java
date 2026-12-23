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

package cn.zclabs.panova.infrastructure.async;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.time.TimeZones;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * ContextTaskDecorator：提交方上下文进入工作线程，任务结束后不残留
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-25
 */
class ContextTaskDecoratorTest {

    /**
     * 验证上下文传播和线程复用的测试执行器
     */
    private ThreadPoolTaskExecutor executor;

    @BeforeEach
    void setUp() {
        executor = new ThreadPoolTaskExecutor();
        executor.setCorePoolSize(1);
        executor.setMaxPoolSize(1);
        executor.setTaskDecorator(new ContextTaskDecorator());
        executor.initialize();
    }

    @AfterEach
    void tearDown() {
        executor.shutdown();
        ThreadContext.clearAll();
    }

    @Test
    void decoratePropagatesSubmitterSnapshotToWorker() throws Exception {
        String traceId = "trace-submit";
        UserContext.Session session = UserContext.Session.tenant(7L, 12L, 10L, 20L, null);
        UserContext user = sampleUser(11L).withSession(session);
        OriginContext origin = OriginContext.job("job-async");
        DataScopeContext scope = DataScopeContext.scoped();

        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, traceId);
        UserContextHolder.set(user);
        OriginContextHolder.set(origin);
        DataScopeContextHolder.set(scope);

        AtomicReference<ThreadContext> workerContext = new AtomicReference<>();
        executor.submit(() -> workerContext.set(ThreadContext.capture())).get();

        ThreadContext captured = workerContext.get();
        assertEquals(traceId, captured.traceId());
        assertSame(user, captured.userContext());
        assertSame(session, captured.userContext().session());
        assertSame(origin, captured.originContext());
        assertSame(scope, captured.dataScopeContext());
    }

    @Test
    void secondTaskDoesNotSeeFirstTaskResidue() throws Exception {
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "trace-first");
        WorkspaceTestSupport.bindUser(sampleUser(11L));
        WorkspaceTestSupport.enter(7L);
        OriginContextHolder.set(OriginContext.job("job-first"));
        DataScopeContextHolder.set(DataScopeContext.unscoped());

        executor.submit(() -> {
        }).get();

        ThreadContext.clearAll();

        AtomicReference<Boolean> userPresent = new AtomicReference<>();
        AtomicReference<String> workerTrace = new AtomicReference<>();
        AtomicReference<UserContext.Session> workerTenant = new AtomicReference<>();
        AtomicReference<OriginContext> workerOrigin = new AtomicReference<>();
        AtomicReference<DataScopeContext> workerScope = new AtomicReference<>();

        executor.submit(() -> {
            userPresent.set(UserContextHolder.isPresent());
            workerTrace.set(MDC.get("traceId"));
            workerTenant.set(UserContextHolder.peekSession());
            workerOrigin.set(OriginContextHolder.get());
            workerScope.set(DataScopeContextHolder.get());
        }).get();

        assertFalse(userPresent.get());
        assertNull(workerTrace.get());
        assertNull(workerTenant.get());
        assertNull(workerOrigin.get());
        assertNull(workerScope.get());
    }

    @Test
    void exceptionStillRestoresWorkerThread() throws Exception {
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, "trace-boom");
        WorkspaceTestSupport.bindUser(sampleUser(3L));
        WorkspaceTestSupport.enter(5L);
        OriginContextHolder.set(OriginContext.job("job-boom"));
        DataScopeContextHolder.set(DataScopeContext.unscoped());

        Future<?> failed = executor.submit(() -> {
            throw new RuntimeException("boom");
        });
        assertThrows(ExecutionException.class, failed::get);

        ThreadContext.clearAll();

        AtomicReference<Boolean> userPresent = new AtomicReference<>();
        AtomicReference<String> workerTrace = new AtomicReference<>();
        executor.submit(() -> {
            userPresent.set(UserContextHolder.isPresent());
            workerTrace.set(MDC.get("traceId"));
        }).get();

        assertFalse(userPresent.get());
        assertNull(workerTrace.get());
    }

    private static UserContext sampleUser(Long userId) {
        return new UserContext(userId, "u", "n", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
    }
}
