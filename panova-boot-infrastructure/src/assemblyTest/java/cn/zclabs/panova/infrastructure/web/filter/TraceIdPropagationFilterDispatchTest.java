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

package cn.zclabs.panova.infrastructure.web.filter;

import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarmHook;
import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import jakarta.servlet.DispatcherType;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ResponseBody;

import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.mockito.Mockito.mock;

/**
 * 验证 Callable 异步返回的 ASYNC dispatch 沿用首轮 traceId
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-02
 */
class TraceIdPropagationFilterDispatchTest {

    /**
     * 每轮 dispatch 进入过滤器链之后看到的 MDC traceId
     *
     * @param dispatcherType dispatch 类型
     * @param traceId        MDC 中的 traceId
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    record DispatchRecord(DispatcherType dispatcherType, String traceId) {
    }

    /**
     * 记录各次请求分派中的链路标识，验证传播与清理
     */
    private final List<DispatchRecord> records = new CopyOnWriteArrayList<>();

    /**
     * 通过真实 MVC 调用链验证请求处理的测试客户端
     */
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        TraceProperties traceProperties = new TraceProperties();
        traceProperties.setAcceptInbound(false);
        Filter recordingFilter = (request, response, chain) -> {
            records.add(new DispatchRecord(request.getDispatcherType(), MDC.get(ThreadContext.TRACE_ID_MDC_KEY)));
            chain.doFilter(request, response);
        };
        mockMvc = MockMvcBuilders.standaloneSetup(new CallableProbeController())
            .addFilters(new TraceIdPropagationFilter(emptyHookProvider(), traceProperties), recordingFilter)
            .build();
    }

    @AfterEach
    void tearDown() {
        MDC.clear();
    }

    @Test
    void asyncDispatchReusesTraceIdFromFirstDispatch() throws Exception {
        MvcResult mvcResult = mockMvc.perform(get("/probe/callable"))
            .andExpect(request().asyncStarted())
            .andReturn();
        String headerTraceId = mvcResult.getResponse().getHeader(TraceHeaders.TRACE_ID);
        assertNotNull(headerTraceId);

        mockMvc.perform(asyncDispatch(mvcResult))
            .andExpect(status().isOk());

        assertEquals(2, records.size());
        assertEquals(DispatcherType.REQUEST, records.get(0).dispatcherType());
        assertEquals(DispatcherType.ASYNC, records.get(1).dispatcherType());
        assertEquals(headerTraceId, records.get(0).traceId());
        assertEquals(headerTraceId, records.get(1).traceId());
        assertNull(MDC.get(ThreadContext.TRACE_ID_MDC_KEY));
    }

    @Controller
    static class CallableProbeController {

        @GetMapping("/probe/callable")
        @ResponseBody
        Callable<String> callable() {
            return () -> "ok";
        }
    }

    /**
     * 没有告警实现的提供者
     *
     * @return {@link ObjectProvider} 始终返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-02
     */
    @SuppressWarnings("unchecked")
    private static ObjectProvider<UntrustedTraceSourceAlarmHook> emptyHookProvider() {
        return mock(ObjectProvider.class);
    }
}
