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

package cn.zclabs.panova.infrastructure.datascope.web;

import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

/**
 * 每次派发按登录身份重建数据范围，平台与租户请求都不能默认放行，离开请求线程后清理上下文
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeHandlerInterceptorTest {

    /** 被测 MVC 拦截器 */
    private final DataScopeHandlerInterceptor interceptor = new DataScopeHandlerInterceptor();
    /** 测试请求 */
    private final MockHttpServletRequest request = new MockHttpServletRequest();
    /** 测试响应 */
    private final MockHttpServletResponse response = new MockHttpServletResponse();

    @BeforeEach
    @AfterEach
    void clearContext() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
    }

    @Test
    void sameRequestReloadsContextOnEachDispatch() {
        UserContextHolder.set(mock(UserContext.class));
        Object handler = new Object();
        assertTrue(interceptor.preHandle(request, response, handler));
        assertTrue(DataScopeContextHolder.get().isScoped());
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        assertTrue(interceptor.preHandle(request, response, handler));
        assertTrue(DataScopeContextHolder.get().isScoped());
    }

    @Test
    void tenantUserIsScoped() {
        UserContextHolder.set(UserContext.ofSystem().withSession(UserContext.Session.workspace(1L)));
        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertTrue(DataScopeContextHolder.get().isScoped());
    }

    @Test
    void platformUserIsScoped() {
        UserContextHolder.set(UserContext.ofSystem().withSession(UserContext.Session.workspace(null)));
        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertTrue(DataScopeContextHolder.get().isScoped());
    }

    @Test
    void missingIdentityClearsPreviousContext() {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        assertTrue(interceptor.preHandle(request, response, new Object()));
        assertNull(DataScopeContextHolder.get());
    }

    @Test
    void asyncHandoffClearsContext() {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        interceptor.afterConcurrentHandlingStarted(request, response, new Object());
        assertNull(DataScopeContextHolder.get());
    }

    @Test
    void failedRequestClearsContext() {
        DataScopeContextHolder.set(DataScopeContext.scoped());
        interceptor.afterCompletion(request, response, new Object(), new IllegalStateException("test"));
        assertNull(DataScopeContextHolder.get());
    }
}
