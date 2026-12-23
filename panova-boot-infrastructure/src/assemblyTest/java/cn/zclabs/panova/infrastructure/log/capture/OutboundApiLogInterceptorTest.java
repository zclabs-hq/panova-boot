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

package cn.zclabs.panova.infrastructure.log.capture;

import cn.dev33.satoken.stp.StpUtil;
import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.enums.LogSource;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import tools.jackson.databind.json.JsonMapper;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * 出站采集不先读完整正文，关闭资源时再记日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
class OutboundApiLogInterceptorTest {

    @Test
    void outboundLogTakesIdentityFromTheCallingThreadWithoutReadingToken() throws Exception {
        LogDispatcher recorder = mock(LogDispatcher.class);
        LogProperties properties = new LogProperties();
        OutboundApiLogInterceptor interceptor = new OutboundApiLogInterceptor(new ApiPayloadCapturer(properties, JsonMapper.builder().build()),
            recorder, properties,
            mock(ExceptionLogRecorder.class));
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        OriginContextHolder.set(OriginContext.web().withImpersonator(new OriginContext.Impersonator(8L, 99L, "平台操作人")));

        try (MockedStatic<StpUtil> stp = org.mockito.Mockito.mockStatic(StpUtil.class)) {
            ClientHttpResponse response = interceptor.intercept(request(), new byte[0],
                (ignored, body) -> new ProbeResponse(new byte[0], new AtomicInteger(), new AtomicBoolean()));
            response.close();

            org.mockito.ArgumentCaptor<ApiLogEventDTO> captured = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
            verify(recorder).dispatchApi(captured.capture());
            assertEquals(99L, captured.getValue().header().actorId());
            assertEquals(LogSource.WEB, captured.getValue().header().source());
            assertEquals(8L, captured.getValue().context().get("impersonation_session_id"));
            stp.verifyNoInteractions();
        } finally {
            OriginContextHolder.clear();
            RequestContextHolder.resetRequestAttributes();
        }
    }

    @Test
    void firstByteAvailableBeforeCloseAndLogUsesPrefix() throws Exception {
        LogDispatcher logDispatcher = mock(LogDispatcher.class);
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setResponseBodyMaxBytes(4);
        OutboundApiLogInterceptor interceptor = new OutboundApiLogInterceptor(
            new ApiPayloadCapturer(properties, JsonMapper.builder().build()), logDispatcher, properties,
            mock(ExceptionLogRecorder.class));
        AtomicInteger reads = new AtomicInteger();
        AtomicBoolean closed = new AtomicBoolean(false);
        byte[] payload = "abcdefgh".getBytes();
        ClientHttpRequestExecution execution = (request, body) -> new ProbeResponse(payload, reads, closed);
        HttpRequest request = mock(HttpRequest.class);
        when(request.getURI()).thenReturn(URI.create("http://peer.example/api"));
        when(request.getMethod()).thenReturn(HttpMethod.GET);
        when(request.getHeaders()).thenReturn(new HttpHeaders());

        ClientHttpResponse response = interceptor.intercept(request, new byte[0], execution);
        verify(logDispatcher, never()).dispatchApi(any());
        int first = response.getBody().read();
        assertEquals('a', first);
        verify(logDispatcher, never()).dispatchApi(any());
        response.getBody().readAllBytes();
        response.close();
        assertTrue(closed.get());
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertEquals("OMITTED", event.capture().get("response_body") instanceof java.util.Map<?, ?> meta
            ? meta.get("status") : null);
        assertEquals(Boolean.TRUE, ((Map<?, ?>) event.capture().get("response_read")).get("eof"));
    }

    @Test
    void recordsQueryStringAndTruncatesOversizedJson() throws Exception {
        LogDispatcher logDispatcher = mock(LogDispatcher.class);
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setResponseBodyMaxBytes(32);
        properties.getCapture().getApi().setResponseBypassMaxBytes(4096);
        OutboundApiLogInterceptor interceptor = new OutboundApiLogInterceptor(
            new ApiPayloadCapturer(properties, JsonMapper.builder().build()), logDispatcher, properties,
            mock(ExceptionLogRecorder.class));
        AtomicBoolean closed = new AtomicBoolean(false);
        String json = "{\"ok\":true,\"pad\":\"" + "x".repeat(80) + "\"}";
        ClientHttpRequestExecution execution =
            (request, body) -> new ProbeResponse(json.getBytes(), new AtomicInteger(), closed);
        HttpRequest request = mock(HttpRequest.class);
        when(request.getURI()).thenReturn(URI.create("http://peer.example/api?token=leak&q=1"));
        when(request.getMethod()).thenReturn(HttpMethod.GET);
        when(request.getHeaders()).thenReturn(new HttpHeaders());

        ClientHttpResponse response = interceptor.intercept(request, new byte[0], execution);
        response.getBody().readAllBytes();
        response.close();

        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertEquals(List.of("***"), event.queryParams().get("token"));
        assertEquals(List.of("1"), event.queryParams().get("q"));
        assertEquals("TRUNCATED", event.capture().get("response_body") instanceof Map<?, ?> meta
            ? meta.get("status") : null);
        assertTrue(closed.get());
    }

    @Test
    void readFailureIsPreservedAndOriginalResponseStillCloses() throws Exception {
        LogDispatcher logDispatcher = mock(LogDispatcher.class);
        OutboundApiLogInterceptor interceptor = interceptor(logDispatcher);
        AtomicBoolean closed = new AtomicBoolean(false);
        ClientHttpRequestExecution execution = (request, body) -> new FailingBodyResponse(closed);
        HttpRequest request = request();

        ClientHttpResponse response = interceptor.intercept(request, new byte[0], execution);
        assertThrows(IOException.class, () -> response.getBody().read());
        response.close();
        assertTrue(closed.get());
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher).dispatchApi(captor.capture());
        assertEquals("IOException", ((Map<?, ?>) captor.getValue().capture().get("response_read")).get("error"));
    }

    @Test
    void statusReadFailureClosesOriginalResponse() throws Exception {
        LogDispatcher logDispatcher = mock(LogDispatcher.class);
        OutboundApiLogInterceptor interceptor = interceptor(logDispatcher);
        AtomicBoolean closed = new AtomicBoolean(false);
        ClientHttpRequestExecution execution = (request, body) -> new FailingStatusResponse(closed);
        assertThrows(IllegalStateException.class, () -> interceptor.intercept(request(), new byte[0], execution));
        assertTrue(closed.get());
        verify(logDispatcher).dispatchApi(any());
    }

    /**
     * 装配拦截器
     *
     * @param logDispatcher 日志分发
     * @return {@link OutboundApiLogInterceptor} 拦截器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static OutboundApiLogInterceptor interceptor(LogDispatcher logDispatcher) {
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setResponseBodyMaxBytes(4);
        return new OutboundApiLogInterceptor(
            new ApiPayloadCapturer(properties, JsonMapper.builder().build()), logDispatcher, properties,
            mock(ExceptionLogRecorder.class));
    }

    /**
     * 空请求
     *
     * @return {@link HttpRequest} 请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static HttpRequest request() {
        HttpRequest request = mock(HttpRequest.class);
        when(request.getURI()).thenReturn(URI.create("http://peer.example/api"));
        when(request.getMethod()).thenReturn(HttpMethod.GET);
        when(request.getHeaders()).thenReturn(new HttpHeaders());
        return request;
    }

    /**
     * 探测响应，读一个字节就算交出首字节
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static final class ProbeResponse implements ClientHttpResponse {

        /**
         * 记录原始响应是否已关闭，验证异常路径也会释放资源
         */
        private final AtomicBoolean closed;

        /**
         * 模拟业务调用方实际读取的响应正文流
         */
        private final InputStream body;

        private ProbeResponse(byte[] payload, AtomicInteger reads, AtomicBoolean closed) {
            this.closed = closed;
            this.body = new ByteArrayInputStream(payload) {
                @Override
                public int read() {
                    reads.incrementAndGet();
                    return super.read();
                }

                @Override
                public int read(byte[] buffer, int offset, int length) {
                    reads.incrementAndGet();
                    return super.read(buffer, offset, length);
                }
            };
        }

        @Override
        public org.springframework.http.HttpStatusCode getStatusCode() {
            return HttpStatus.OK;
        }

        @Override
        public String getStatusText() {
            return "OK";
        }

        @Override
        public HttpHeaders getHeaders() {
            HttpHeaders headers = new HttpHeaders();
            headers.set(HttpHeaders.CONTENT_TYPE, "application/json");
            return headers;
        }

        @Override
        public InputStream getBody() {
            return body;
        }

        @Override
        public void close() {
            closed.set(true);
        }
    }

    /**
     * 读正文失败
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static final class FailingBodyResponse implements ClientHttpResponse {

        /**
         * 记录原始响应是否已关闭，验证异常路径也会释放资源
         */
        private final AtomicBoolean closed;

        private FailingBodyResponse(AtomicBoolean closed) {
            this.closed = closed;
        }

        @Override
        public org.springframework.http.HttpStatusCode getStatusCode() {
            return HttpStatus.OK;
        }

        @Override
        public String getStatusText() {
            return "OK";
        }

        @Override
        public HttpHeaders getHeaders() {
            return new HttpHeaders();
        }

        @Override
        public InputStream getBody() {
            return new InputStream() {
                @Override
                public int read() throws IOException {
                    throw new IOException("peer reset");
                }
            };
        }

        @Override
        public void close() {
            closed.set(true);
        }
    }

    /**
     * 读状态失败
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static final class FailingStatusResponse implements ClientHttpResponse {

        /**
         * 记录原始响应是否已关闭，验证异常路径也会释放资源
         */
        private final AtomicBoolean closed;

        private FailingStatusResponse(AtomicBoolean closed) {
            this.closed = closed;
        }

        @Override
        public org.springframework.http.HttpStatusCode getStatusCode() {
            throw new IllegalStateException("status unavailable");
        }

        @Override
        public String getStatusText() {
            return "ERR";
        }

        @Override
        public HttpHeaders getHeaders() {
            return new HttpHeaders();
        }

        @Override
        public InputStream getBody() {
            return InputStream.nullInputStream();
        }

        @Override
        public void close() {
            closed.set(true);
        }
    }
}
