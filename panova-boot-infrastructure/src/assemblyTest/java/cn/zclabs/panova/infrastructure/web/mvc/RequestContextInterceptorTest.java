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

package cn.zclabs.panova.infrastructure.web.mvc;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.common.time.TimeZones;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import io.swagger.v3.oas.annotations.Operation;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.web.method.HandlerMethod;

import java.util.List;
import java.util.Locale;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 验证请求初始化、异步交接和完成时的上下文清理，以及接口元数据登记
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class RequestContextInterceptorTest {

    /**
     * 被测请求拦截器，验证上下文清理与接口元数据写入
     */
    private final RequestContextInterceptor interceptor = new RequestContextInterceptor();

    @AfterEach
    void clear() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void preHandleClearsStaleContexts() throws Exception {
        seedContexts();
        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object()));
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peek());
        assertFalse((UserContextHolder.peekSession() != null));
        assertNull(UserContextHolder.peekSession());
    }

    @Test
    void afterConcurrentHandlingStartedClearsOriginalThread() {
        seedContexts();
        interceptor.afterConcurrentHandlingStarted(new MockHttpServletRequest(), new MockHttpServletResponse(),
            new Object());
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peek());
        assertFalse((UserContextHolder.peekSession() != null));
        assertNull(UserContextHolder.peekSession());
    }

    @Test
    void afterCompletionClearsContexts() {
        seedContexts();
        interceptor.afterCompletion(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object(), null);
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertNull(UserContextHolder.peek());
        assertFalse((UserContextHolder.peekSession() != null));
        assertNull(UserContextHolder.peekSession());
    }

    @Test
    void preHandleWritesOperationMetadataIntoTheDraft() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        ApiLogDraft draft = ApiLogDraft.start(request, null);
        HandlerMethod handler = new HandlerMethod(new Endpoints(), Endpoints.class.getDeclaredMethod("approve"));

        assertTrue(interceptor.preHandle(request, new MockHttpServletResponse(), handler));

        assertEquals("审核订单", draft.getOperation().actionName());
    }

    @Test
    void usesRequestedLanguageAndFallsBackToChinese() throws Exception {
        MockHttpServletRequest englishRequest = new MockHttpServletRequest();
        englishRequest.addHeader(RequestContextInterceptor.LANGUAGE_HEADER, "en-US");
        assertTrue(interceptor.preHandle(englishRequest, new MockHttpServletResponse(), new Object()));
        assertEquals(Locale.US, LocaleContextHolder.getLocale());

        MockHttpServletRequest unsupportedRequest = new MockHttpServletRequest();
        unsupportedRequest.addHeader(RequestContextInterceptor.LANGUAGE_HEADER, "fr-FR");
        assertTrue(interceptor.preHandle(unsupportedRequest, new MockHttpServletResponse(), new Object()));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleContextHolder.getLocale());

        assertTrue(interceptor.preHandle(new MockHttpServletRequest(), new MockHttpServletResponse(), new Object()));
        assertEquals(Locale.SIMPLIFIED_CHINESE, LocaleContextHolder.getLocale());
    }

    private static class Endpoints {
        @Operation(summary = "审核订单")
        void approve() {
        }
    }

    private static void seedContexts() {
        WorkspaceTestSupport.bindUser(new UserContext(1L, "a", "n", null, null, List.of(), List.of(), List.of(), null, null,
            List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null));
        WorkspaceTestSupport.enter(9L);
        DataScopeContextHolder.set(DataScopeContext.scoped());
    }
}
