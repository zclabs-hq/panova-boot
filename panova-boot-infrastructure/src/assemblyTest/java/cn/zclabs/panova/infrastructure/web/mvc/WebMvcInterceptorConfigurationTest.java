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

import cn.dev33.satoken.interceptor.SaInterceptor;
import jakarta.servlet.DispatcherType;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.handler.MappedInterceptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 登录校验和注解鉴权只在请求首次分派时执行，ASYNC、ERROR 分派不调用被包装的拦截器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class WebMvcInterceptorConfigurationTest {

    /**
     * 处理请求的对象，拦截器只原样传递
     */
    private static final Object HANDLER = new Object();

    /**
     * 请求上下文拦截器，不受分派类型限制
     */
    private final RequestContextInterceptor requestContextInterceptor = mock(RequestContextInterceptor.class);

    /**
     * 登录校验拦截器
     */
    private final SaInterceptor saInterceptor = mock(SaInterceptor.class);

    /**
     * 注解鉴权拦截器
     */
    private final SaInterceptor saAnnotationInterceptor = mock(SaInterceptor.class);

    @Test
    void asyncAndErrorDispatchSkipSecurityInterceptors() throws Exception {
        List<HandlerInterceptor> interceptors = securityInterceptors();
        MockHttpServletResponse response = new MockHttpServletResponse();

        for (DispatcherType type : List.of(DispatcherType.ASYNC, DispatcherType.ERROR)) {
            MockHttpServletRequest request = new MockHttpServletRequest();
            request.setDispatcherType(type);
            for (HandlerInterceptor interceptor : interceptors) {
                assertTrue(interceptor.preHandle(request, response, HANDLER));
                interceptor.postHandle(request, response, HANDLER, null);
                interceptor.afterCompletion(request, response, HANDLER, null);
            }
        }

        verifyNoInteractions(saInterceptor, saAnnotationInterceptor);
    }

    @Test
    void requestDispatchRunsSecurityInterceptors() throws Exception {
        when(saInterceptor.preHandle(any(), any(), any())).thenReturn(true);
        when(saAnnotationInterceptor.preHandle(any(), any(), any())).thenReturn(true);
        MockHttpServletRequest request = new MockHttpServletRequest();
        MockHttpServletResponse response = new MockHttpServletResponse();

        for (HandlerInterceptor interceptor : securityInterceptors()) {
            assertTrue(interceptor.preHandle(request, response, HANDLER));
            interceptor.afterCompletion(request, response, HANDLER, null);
        }

        verify(saInterceptor).preHandle(request, response, HANDLER);
        verify(saAnnotationInterceptor).preHandle(request, response, HANDLER);
        verify(saInterceptor).afterCompletion(request, response, HANDLER, null);
        verify(saAnnotationInterceptor).afterCompletion(request, response, HANDLER, null);
    }

    private List<HandlerInterceptor> securityInterceptors() {
        ExposedInterceptorRegistry registry = new ExposedInterceptorRegistry();
        new WebMvcInterceptorConfiguration(requestContextInterceptor, saInterceptor, saAnnotationInterceptor)
            .addInterceptors(registry);
        List<HandlerInterceptor> interceptors = registry.interceptors().stream()
            .map(MappedInterceptor.class::cast)
            .map(MappedInterceptor::getInterceptor)
            .filter(interceptor -> interceptor != requestContextInterceptor)
            .toList();
        assertEquals(2, interceptors.size());
        return interceptors;
    }

    /**
     * 公开注册结果，供测试取出包装后的拦截器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static final class ExposedInterceptorRegistry extends InterceptorRegistry {

        List<Object> interceptors() {
            return getInterceptors();
        }
    }
}
