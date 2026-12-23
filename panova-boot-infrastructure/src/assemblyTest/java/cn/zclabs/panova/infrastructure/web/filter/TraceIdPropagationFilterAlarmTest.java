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

import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarm;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarmHook;
import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 只有开启入站信任、带了信赖源头但密钥不一致时才告警；告警失败不影响请求继续处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-31
 */
class TraceIdPropagationFilterAlarmTest {

    /**
     * 后端配置的共享密钥
     */
    private static final String SECRET = "backend-secret";

    /**
     * 入站追踪配置
     */
    private final TraceProperties traceProperties = new TraceProperties();

    /**
     * 告警回调
     */
    private final UntrustedTraceSourceAlarmHook hook = mock(UntrustedTraceSourceAlarmHook.class);

    /**
     * 被测过滤器
     */
    private TraceIdPropagationFilter filter;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        traceProperties.setInboundSecret(SECRET);
        ObjectProvider<UntrustedTraceSourceAlarmHook> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(hook);
        filter = new TraceIdPropagationFilter(provider, traceProperties);
    }

    @Test
    void mismatchedSecretAlarmsWithoutHeaderValues() throws Exception {
        MockHttpServletRequest request = request("wrong-secret");
        request.addHeader(TraceHeaders.TRACE_ID, "0123456789abcdef0123456789abcdef");

        MockFilterChain chain = filter(request);

        assertNotNull(chain.getRequest());
        ArgumentCaptor<UntrustedTraceSourceAlarm> captor = ArgumentCaptor.forClass(UntrustedTraceSourceAlarm.class);
        verify(hook).alarm(captor.capture());
        UntrustedTraceSourceAlarm alarm = captor.getValue();
        assertEquals("10.0.0.12", alarm.remoteAddr());
        assertEquals("GET /sys/user/page", alarm.requestPath());
        assertNotNull(alarm.occurredAt());
        assertFalse(alarm.toString().contains("wrong-secret"));
        assertFalse(alarm.toString().contains(SECRET));
    }

    @Test
    void requestWithoutSourceHeaderDoesNotAlarm() throws Exception {
        filter(request(null));

        verifyNoInteractions(hook);
    }

    @Test
    void matchingSecretDoesNotAlarm() throws Exception {
        filter(request(SECRET));

        verifyNoInteractions(hook);
    }

    @Test
    void disabledInboundTrustDoesNotAlarm() throws Exception {
        traceProperties.setAcceptInbound(false);

        filter(request("wrong-secret"));

        verifyNoInteractions(hook);
    }

    @Test
    void alarmFailureDoesNotStopRequest() throws Exception {
        doThrow(new IllegalStateException("executor rejected")).when(hook).alarm(any());
        MockHttpServletRequest request = request("wrong-secret");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertNotNull(chain.getRequest());
        assertNotNull(response.getHeader(TraceHeaders.TRACE_ID));
    }

    /**
     * 构造来自代理地址的请求
     *
     * @param source 信赖源头的值，为空时不带该头
     * @return {@link MockHttpServletRequest} 请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private static MockHttpServletRequest request(String source) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/sys/user/page");
        request.setRemoteAddr("10.0.0.12");
        request.setQueryString("token=abc");
        if (source != null) {
            request.addHeader(TraceHeaders.TRACE_SOURCE, source);
        }
        return request;
    }

    /**
     * 让请求经过过滤器
     *
     * @param request 请求
     * @return {@link MockFilterChain} 记录了放行请求的过滤器链
     * @throws Exception 过滤器异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-31
     */
    private MockFilterChain filter(MockHttpServletRequest request) throws Exception {
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return chain;
    }
}
