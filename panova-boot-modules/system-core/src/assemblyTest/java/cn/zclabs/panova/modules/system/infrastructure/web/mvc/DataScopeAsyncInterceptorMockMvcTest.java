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

package cn.zclabs.panova.modules.system.infrastructure.web.mvc;

import cn.zclabs.panova.common.time.TimeZones;
import cn.dev33.satoken.interceptor.SaInterceptor;
import cn.zclabs.panova.common.context.DataScopeContext;
import cn.zclabs.panova.common.context.DataScopeContextHolder;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.context.UserContext;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.context.WorkspaceTestSupport;
import cn.zclabs.panova.infrastructure.datascope.web.DataScopeHandlerInterceptor;
import cn.zclabs.panova.infrastructure.web.mvc.RequestContextInterceptor;
import cn.zclabs.panova.infrastructure.web.mvc.WebMvcInterceptorConfiguration;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.slf4j.MDC;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.Ordered;
import org.springframework.stereotype.Controller;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestConstructor;
import org.springframework.test.context.junit.jupiter.SpringExtension;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.servlet.AsyncHandlerInterceptor;
import org.springframework.web.servlet.HandlerInterceptor;
import org.springframework.web.servlet.config.annotation.AsyncSupportConfigurer;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 使用 MockMvc 验证普通请求、异步派发和异常处理时的数据范围上下文初始化与清理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
@ExtendWith(SpringExtension.class)
@WebAppConfiguration
@ContextConfiguration(classes = DataScopeAsyncInterceptorMockMvcTest.TestWebConfig.class)
@TestConstructor(autowireMode = TestConstructor.AutowireMode.ALL)
class DataScopeAsyncInterceptorMockMvcTest {

    /**
     * 模拟请求进入时绑定的链路标识
     */
    private static final String REQUEST_TRACE_ID = "0123456789abcdef0123456789abcdef";

    /**
     * 按顺序记录异步 MVC 生命周期回调
     */
    static final List<String> LIFECYCLE_EVENTS = new CopyOnWriteArrayList<>();

    /**
     * 记录每次 preHandle 观察到的数据范围上下文
     */
    static final List<DataScopeContext> PRE_HANDLE_SNAPSHOTS = new CopyOnWriteArrayList<>();

    /**
     * 保存异步任务实际读取到的数据范围
     */
    static final AtomicReference<DataScopeContext> SEEN_IN_ASYNC_BODY = new AtomicReference<>();

    /**
     * 保存异步任务实际读取到的链路标识
     */
    static final AtomicReference<String> SEEN_TRACE_IN_ASYNC_BODY = new AtomicReference<>();

    /**
     * 将测试用 DeferredResult 暴露给断言线程控制完成时机
     */
    static final AtomicReference<DeferredResult<String>> DEFERRED_HOLDER = new AtomicReference<>();

    /**
     * 装配 MVC 拦截器链的测试应用上下文
     */
    private final WebApplicationContext webApplicationContext;

    /**
     * 通过真实 MVC 调用链验证请求处理的测试客户端
     */
    private MockMvc mockMvc;

    DataScopeAsyncInterceptorMockMvcTest(WebApplicationContext webApplicationContext) {
        this.webApplicationContext = webApplicationContext;
    }

    @BeforeEach
    void setUp() {
        LIFECYCLE_EVENTS.clear();
        PRE_HANDLE_SNAPSHOTS.clear();
        SEEN_IN_ASYNC_BODY.set(null);
        SEEN_TRACE_IN_ASYNC_BODY.set(null);
        DEFERRED_HOLDER.set(null);
        mockMvc = MockMvcBuilders.webAppContextSetup(webApplicationContext).build();
    }

    @AfterEach
    void tearDown() {
        DataScopeContextHolder.clear();
        UserContextHolder.clear();
        MDC.clear();
    }

    @Test
    void syncScopedThenAnonymousRequestStartsFresh() throws Exception {
        mockMvc.perform(get("/probe/sync").header("X-Test-Auth", "true"))
            .andExpect(status().isOk());
        assertTrue(PRE_HANDLE_SNAPSHOTS.getLast().isScoped());
        assertTrue(LIFECYCLE_EVENTS.contains("global:preHandle"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:preHandle"));
        assertTrue(LIFECYCLE_EVENTS.contains("global:afterCompletion"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterCompletion"));
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());

        LIFECYCLE_EVENTS.clear();
        PRE_HANDLE_SNAPSHOTS.clear();
        mockMvc.perform(get("/probe/sync"))
            .andExpect(status().isOk());
        assertNull(PRE_HANDLE_SNAPSHOTS.getLast());
        assertNull(DataScopeContextHolder.get());
    }

    @Test
    void unauthenticatedKeepsDataScopeNull() throws Exception {
        mockMvc.perform(get("/probe/sync"))
            .andExpect(status().isOk());
        assertNull(PRE_HANDLE_SNAPSHOTS.getLast());
        assertNull(DataScopeContextHolder.get());
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterCompletion"));
    }

    @Test
    void callableAsyncDispatchClearsOnConcurrentThenWorkerSeesScoped() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/probe/callable").header("X-Test-Auth", "true"))
            .andExpect(request().asyncStarted())
            .andReturn();
        assertTrue(LIFECYCLE_EVENTS.contains("global:afterConcurrent"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterConcurrent"));
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());

        LIFECYCLE_EVENTS.clear();
        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());
        assertTrue(SEEN_IN_ASYNC_BODY.get().isScoped());
        assertEquals(REQUEST_TRACE_ID, SEEN_TRACE_IN_ASYNC_BODY.get());
        assertTrue(LIFECYCLE_EVENTS.contains("global:preHandle"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:preHandle"));
        assertTrue(LIFECYCLE_EVENTS.contains("global:afterCompletion"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterCompletion"));
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertFalse((UserContextHolder.peekSession() != null));
        // 异步派发重新建立上下文，不能复用请求线程的状态
        assertEquals(2, PRE_HANDLE_SNAPSHOTS.size());
        assertTrue(PRE_HANDLE_SNAPSHOTS.getLast().isScoped());
    }

    @Test
    void secondHttpRequestMustLoadAgain() throws Exception {
        mockMvc.perform(get("/probe/sync").header("X-Test-Auth", "true"))
            .andExpect(status().isOk());
        assertTrue(PRE_HANDLE_SNAPSHOTS.getLast().isScoped());

        // 新请求按当前身份重新建立上下文，不沿用线程上残留的范围
        DataScopeContextHolder.set(DataScopeContext.unscoped());
        mockMvc.perform(get("/probe/sync").header("X-Test-Auth", "true"))
            .andExpect(status().isOk());
        assertTrue(PRE_HANDLE_SNAPSHOTS.getLast().isScoped());
    }

    @Test
    void deferredResultAsyncDispatchClearsOnConcurrentThenReestablishesScoped() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/probe/deferred").header("X-Test-Auth", "true"))
            .andExpect(request().asyncStarted())
            .andReturn();
        assertTrue(LIFECYCLE_EVENTS.contains("global:afterConcurrent"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterConcurrent"));
        assertNull(DataScopeContextHolder.get());

        DEFERRED_HOLDER.get().setResult("ok");
        LIFECYCLE_EVENTS.clear();
        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());
        assertTrue(PRE_HANDLE_SNAPSHOTS.getLast().isScoped());
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:preHandle"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterCompletion"));
        assertNull(DataScopeContextHolder.get());
    }

    @Test
    void exceptionStillRunsAfterCompletionAndClearsContexts() throws Exception {
        try {
            mockMvc.perform(get("/probe/error").header("X-Test-Auth", "true")).andReturn();
        } catch (Exception ignored) {
            // 无统一异常处理时可能向外抛，afterCompletion 仍应执行
        }
        assertTrue(LIFECYCLE_EVENTS.contains("global:afterCompletion"));
        assertTrue(LIFECYCLE_EVENTS.contains("dataScope:afterCompletion"));
        assertNull(DataScopeContextHolder.get());
        assertFalse(UserContextHolder.isPresent());
        assertFalse((UserContextHolder.peekSession() != null));
    }

    @EnableWebMvc
    @Configuration
    @Import(WebMvcInterceptorConfiguration.class)
    static class TestWebConfig implements WebMvcConfigurer {

        @Bean
        AsyncProbeController asyncProbeController() {
            return new AsyncProbeController();
        }

        @Bean
        RequestContextInterceptor requestContextInterceptor() {
            return new RequestContextInterceptor();
        }

        @Bean(name = "saInterceptor")
        SaInterceptor saInterceptor() {
            return passthroughSa();
        }

        @Bean(name = "saAnnotationInterceptor")
        SaInterceptor saAnnotationInterceptor() {
            return passthroughSa();
        }

        @Override
        public void addInterceptors(InterceptorRegistry registry) {
            registry.addInterceptor(recordingOnly("global")).order(Ordered.HIGHEST_PRECEDENCE);
            registry.addInterceptor(new HandlerInterceptor() {
                @Override
                public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                    if ("true".equals(request.getHeader("X-Test-Auth"))) {
                        WorkspaceTestSupport.bindUser(sampleUser());
                        WorkspaceTestSupport.enter(9L);
                        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, REQUEST_TRACE_ID);
                    }
                    return true;
                }
            }).order(Ordered.HIGHEST_PRECEDENCE + 3);
            registry.addInterceptor(recording("dataScope", new DataScopeHandlerInterceptor()))
                .order(Ordered.HIGHEST_PRECEDENCE + 4);
            registry.addInterceptor(new HandlerInterceptor() {
                @Override
                public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                    PRE_HANDLE_SNAPSHOTS.add(DataScopeContextHolder.get());
                    return true;
                }
            }).order(Ordered.HIGHEST_PRECEDENCE + 5);
        }

        @Override
        public void configureAsyncSupport(AsyncSupportConfigurer configurer) {
            configurer.setTaskExecutor(new org.springframework.core.task.SimpleAsyncTaskExecutor("data-scope-async-test-"));
        }

        private static SaInterceptor passthroughSa() {
            SaInterceptor interceptor = mock(SaInterceptor.class);
            try {
                when(interceptor.preHandle(any(), any(), any())).thenReturn(true);
            } catch (Exception ex) {
                throw new IllegalStateException(ex);
            }
            return interceptor;
        }

        private static AsyncHandlerInterceptor recordingOnly(String name) {
            return new AsyncHandlerInterceptor() {
                @Override
                public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
                    LIFECYCLE_EVENTS.add(name + ":preHandle");
                    return true;
                }

                @Override
                public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response,
                                                           Object handler) {
                    LIFECYCLE_EVENTS.add(name + ":afterConcurrent");
                }

                @Override
                public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                            Exception ex) {
                    LIFECYCLE_EVENTS.add(name + ":afterCompletion");
                }
            };
        }

        private static AsyncHandlerInterceptor recording(String name, AsyncHandlerInterceptor target) {
            return new AsyncHandlerInterceptor() {
                @Override
                public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler)
                    throws Exception {
                    LIFECYCLE_EVENTS.add(name + ":preHandle");
                    return target.preHandle(request, response, handler);
                }

                @Override
                public void afterConcurrentHandlingStarted(HttpServletRequest request, HttpServletResponse response,
                                                           Object handler) throws Exception {
                    LIFECYCLE_EVENTS.add(name + ":afterConcurrent");
                    target.afterConcurrentHandlingStarted(request, response, handler);
                }

                @Override
                public void afterCompletion(HttpServletRequest request, HttpServletResponse response, Object handler,
                                            Exception ex) throws Exception {
                    LIFECYCLE_EVENTS.add(name + ":afterCompletion");
                    target.afterCompletion(request, response, handler, ex);
                }
            };
        }

        private static UserContext sampleUser() {
            return new UserContext(1L, "a", "n", null, null, List.of(), List.of(), List.of(), null, null,
                List.of(), null, null, List.of(), List.of(), Map.of(), Map.of(), TimeZones.DEFAULT_ID, null, null);
        }
    }

    @Controller
    static class AsyncProbeController {

        @GetMapping("/probe/sync")
        @ResponseBody
        String sync() {
            return "ok";
        }

        @GetMapping("/probe/callable")
        @ResponseBody
        Callable<String> callable() {
            return () -> {
                SEEN_IN_ASYNC_BODY.set(DataScopeContextHolder.get());
                SEEN_TRACE_IN_ASYNC_BODY.set(MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
                return "ok";
            };
        }

        @GetMapping("/probe/deferred")
        @ResponseBody
        DeferredResult<String> deferred() {
            DeferredResult<String> result = new DeferredResult<>();
            DEFERRED_HOLDER.set(result);
            return result;
        }

        @GetMapping("/probe/error")
        @ResponseBody
        String error() {
            throw new IllegalStateException("boom");
        }
    }
}
