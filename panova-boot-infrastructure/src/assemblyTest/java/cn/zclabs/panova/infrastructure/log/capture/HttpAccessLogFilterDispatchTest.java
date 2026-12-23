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

import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Reason;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.apache.catalina.connector.ClientAbortException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockAsyncContext;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseBody;
import org.springframework.web.servlet.HandlerInterceptor;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.Callable;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.asyncDispatch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 接口日志草稿在请求结束时写入：同步写一次，异步收尾写一次，未进入控制器的请求同样写入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
class HttpAccessLogFilterDispatchTest {

    /**
     * 同步请求返回的正文，用于核对接口日志采集结果
     */
    private static final String SYNC_BODY = "{\"ok\":true}";

    /**
     * 声明为只记失败的接口元数据；正式请求由 RequestContextInterceptor 写入草稿，测试由 {@link FailureOnlyInterceptor} 代替
     */
    private static final ApiOperationMetadata FAILURE_ONLY =
        new ApiOperationMetadata(null, List.of(), ApiLogMode.FAILURE_ONLY);

    /**
     * 带此请求头的请求按只记失败处理
     */
    private static final String FAILURE_ONLY_HEADER = "X-Test-Failure-Only";

    /**
     * 接收测试期间产生的日志事件
     */
    private LogDispatcher logDispatcher;
    /**
     * 通过真实 MVC 调用链验证请求处理的测试客户端
     */
    private MockMvc mockMvc;

    @BeforeEach
    void setUp() {
        mockMvc = buildMvc(new LogProperties());
    }

    /**
     * 按采集上限装配过滤器
     *
     * @param properties 日志配置
     * @return {@link MockMvc} 测试入口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private MockMvc buildMvc(LogProperties properties) {
        logDispatcher = mock(LogDispatcher.class);
        HttpAccessLogFilter filter = new HttpAccessLogFilter(
            new ApiPayloadCapturer(properties, JsonMapper.builder().build()), logDispatcher, properties);
        return MockMvcBuilders.standaloneSetup(new ProbeController())
            .addFilters(filter)
            .addInterceptors(new FailureOnlyInterceptor())
            .build();
    }

    @Test
    void clientIpIsKeptAndRegionIsLeftForTheWriteWorker() throws Exception {
        mockMvc.perform(get("/probe/large-json")
                .with(request -> {
                    request.setRemoteAddr("203.0.113.10");
                    return request;
                }))
            .andExpect(status().isOk());

        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertEquals("203.0.113.10", event.header().clientIp());
        assertNull(event.header().clientRegion());
    }

    @Test
    void requestWithoutHandlerIsRecordedAsNotEnteringController() throws Exception {
        mockMvc.perform(get("/probe/missing"))
            .andExpect(status().isNotFound());

        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertEquals(404, event.httpStatus());
        assertNull(event.route());
        assertEquals(Reason.NOT_ENTERED_CONTROLLER, event.capture().get("reason"));
    }

    @Test
    void syncPostRecordsOnceWhenControllerNotEntered() throws Exception {
        mockMvc.perform(post("/probe/sync")
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"name\":\"x\",\"password\":\"p@ss\"}"))
            .andExpect(status().isOk())
            .andExpect(content().string(SYNC_BODY));

        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertEquals("POST", event.method());
        assertEquals(200, event.httpStatus());
        assertEquals(LogResult.SUCCESS, event.result());
        assertNull(event.requestBody());
        assertNull(event.responseBody());
        assertEquals("SKIPPED", captureStatus(event, "request_body"));
        assertEquals(Reason.NOT_ENTERED_CONTROLLER, captureReason(event, "request_body"));
        assertEquals(Reason.NOT_ENTERED_CONTROLLER, event.capture().get("reason"));
        assertEquals("/probe/sync", event.route());
    }

    @Test
    void callableRecordsOnceAfterAsyncDispatch() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/callable"))
            .andExpect(request().asyncStarted())
            .andReturn();
        mockMvc.perform(asyncDispatch(result))
            .andExpect(status().isOk())
            .andExpect(content().string("async-ok"));
        verify(logDispatcher, times(1)).dispatchApi(any());
    }

    @Test
    void asyncCompleteWithoutDispatchRecordsOnce() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/async-hold"))
            .andExpect(request().asyncStarted())
            .andReturn();
        verify(logDispatcher, org.mockito.Mockito.never()).dispatchApi(any());
        result.getResponse().setStatus(200);
        result.getResponse().getWriter().write("held-ok");
        result.getRequest().getAsyncContext().complete();
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        assertEquals(LogResult.SUCCESS, captor.getValue().result());
        assertEquals("held-ok", result.getResponse().getContentAsString());
    }

    @Test
    void asyncTimeoutKeepsFailureAndDoesNotCommitUntilComplete() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/async-hold"))
            .andExpect(request().asyncStarted())
            .andReturn();
        MockAsyncContext context = (MockAsyncContext) result.getRequest().getAsyncContext();
        for (AsyncListener listener : context.getListeners()) {
            listener.onTimeout(new AsyncEvent(context));
        }
        verify(logDispatcher, org.mockito.Mockito.never()).dispatchApi(any());
        assertFalse(result.getResponse().isCommitted());
        result.getResponse().setStatus(503);
        result.getResponse().getWriter().write("recovered-after-timeout");
        context.complete();
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        assertEquals(LogResult.FAILURE, captor.getValue().result());
        assertEquals(503, captor.getValue().httpStatus());
        assertEquals("recovered-after-timeout", result.getResponse().getContentAsString());
    }

    @Test
    void failureOnlySkipsSuccessfulRequestEntirely() throws Exception {
        mockMvc.perform(get("/probe/large-json").header(FAILURE_ONLY_HEADER, "true"))
            .andExpect(status().isOk());
        verify(logDispatcher, org.mockito.Mockito.never()).dispatchApi(any());
    }

    @Test
    void failureOnlyStillRecordsRejectedRequest() throws Exception {
        mockMvc.perform(get("/probe/rejected").header(FAILURE_ONLY_HEADER, "true"))
            .andExpect(status().isConflict());
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        assertEquals(LogResult.REJECTED, captor.getValue().result());
        assertEquals(409, captor.getValue().httpStatus());
    }

    @Test
    void failureOnlySkipsClientAbortOfAsyncRequest() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/async-hold")
                .header(FAILURE_ONLY_HEADER, "true"))
            .andExpect(request().asyncStarted())
            .andReturn();
        MockAsyncContext context = (MockAsyncContext) result.getRequest().getAsyncContext();
        for (AsyncListener listener : context.getListeners()) {
            listener.onError(new AsyncEvent(context, new ClientAbortException()));
        }
        context.complete();
        verify(logDispatcher, org.mockito.Mockito.never()).dispatchApi(any());
    }

    @Test
    void failureOnlyStillRecordsAsyncTimeout() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/async-hold")
                .header(FAILURE_ONLY_HEADER, "true"))
            .andExpect(request().asyncStarted())
            .andReturn();
        MockAsyncContext context = (MockAsyncContext) result.getRequest().getAsyncContext();
        for (AsyncListener listener : context.getListeners()) {
            listener.onTimeout(new AsyncEvent(context));
        }
        context.complete();
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        assertEquals(LogResult.FAILURE, captor.getValue().result());
    }

    @Test
    void asyncErrorKeepsFailureUntilComplete() throws Exception {
        MvcResult result = mockMvc.perform(get("/probe/async-hold"))
            .andExpect(request().asyncStarted())
            .andReturn();
        MockAsyncContext context = (MockAsyncContext) result.getRequest().getAsyncContext();
        for (AsyncListener listener : context.getListeners()) {
            listener.onError(new AsyncEvent(context, new IOException("async-io")));
        }
        verify(logDispatcher, org.mockito.Mockito.never()).dispatchApi(any());
        assertFalse(result.getResponse().isCommitted());
        result.getResponse().setStatus(200);
        result.getResponse().getWriter().write("recovered-after-error");
        context.complete();
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        assertEquals(LogResult.FAILURE, captor.getValue().result());
        assertEquals("recovered-after-error", result.getResponse().getContentAsString());
    }

    @Test
    void formPostDoesNotMergeBodyIntoQueryParams() throws Exception {
        mockMvc.perform(post("/probe/sync?q=keep")
                .contentType(MediaType.APPLICATION_FORM_URLENCODED)
                .content("name=zhang&password=p@ss-secret-1"))
            .andExpect(status().isOk());
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertEquals(List.of("keep"), event.queryParams().get("q"));
        assertFalse(event.queryParams().containsKey("password"));
        assertFalse(event.queryParams().containsKey("name"));
    }

    @Test
    void responseHeadersKeepLocationAndRetryAfter() throws Exception {
        mockMvc.perform(get("/probe/redirect"))
            .andExpect(status().isFound());
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher).dispatchApi(captor.capture());
        Map<String, List<String>> headers = captor.getValue().responseHeaders();
        assertEquals(List.of("/next"), headers.get("Location"));
        assertEquals(List.of("5"), headers.get("Retry-After"));
        assertFalse(headers.containsKey("User-Agent"));
    }

    @Test
    void draftFinishesOnlyOnce() {
        ApiLogDraft draft = ApiLogDraft.start(new MockHttpServletRequest(), null);
        assertTrue(draft.tryFinish());
        assertFalse(draft.tryFinish());
    }

    @Test
    void oversizedRequestStillReachesControllerWithoutByteCapture() throws Exception {
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setRequestBodyMaxBytes(8);
        mockMvc = buildMvc(properties);
        String json = "{\"name\":\"x\",\"pad\":\"" + "y".repeat(80) + "\"}";
        mockMvc.perform(post("/probe/sync")
                .contentType(MediaType.APPLICATION_JSON)
                .content(json))
            .andExpect(status().isOk())
            .andExpect(content().string(SYNC_BODY));
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertNull(event.requestBody());
        assertEquals("SKIPPED", captureStatus(event, "request_body"));
        assertEquals(Reason.NOT_ENTERED_CONTROLLER, captureReason(event, "request_body"));
    }

    @Test
    void largeJsonResponseReachesClientWithoutByteCapture() throws Exception {
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setResponseBodyMaxBytes(32);
        mockMvc = buildMvc(properties);
        String expected = ProbeController.largeJson();
        mockMvc.perform(get("/probe/large-json"))
            .andExpect(status().isOk())
            .andExpect(content().string(expected));
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertNull(event.responseBody());
        assertEquals("SKIPPED", captureStatus(event, "response_body"));
        assertEquals(Reason.NOT_ENTERED_CONTROLLER, captureReason(event, "response_body"));
    }

    @Test
    void streamedDownloadReachesClientWithoutLoggingBody() throws Exception {
        LogProperties properties = new LogProperties();
        properties.getCapture().getApi().setResponseBodyMaxBytes(32);
        mockMvc = buildMvc(properties);
        byte[] expected = ProbeController.downloadBytes();
        mockMvc.perform(get("/probe/download"))
            .andExpect(status().isOk())
            .andExpect(content().bytes(expected));
        org.mockito.ArgumentCaptor<ApiLogEventDTO> captor = org.mockito.ArgumentCaptor.forClass(ApiLogEventDTO.class);
        verify(logDispatcher, times(1)).dispatchApi(captor.capture());
        ApiLogEventDTO event = captor.getValue();
        assertNull(event.responseBody());
        assertEquals("SKIPPED", captureStatus(event, "response_body"));
        assertEquals(Reason.NOT_ENTERED_CONTROLLER, captureReason(event, "response_body"));
        assertTrue(event.capture().get("response_body") instanceof Map<?, ?>);
    }

    /**
     * 采集状态
     *
     * @param event 事件
     * @param key   采集键
     * @return {@link String} 状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static String captureStatus(ApiLogEventDTO event, String key) {
        Object meta = event.capture().get(key);
        return meta instanceof Map<?, ?> map ? String.valueOf(map.get("status")) : null;
    }

    /**
     * 省略原因
     *
     * @param event 事件
     * @param key   采集键
     * @return {@link String} 原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static String captureReason(ApiLogEventDTO event, String key) {
        Object meta = event.capture().get(key);
        return meta instanceof Map<?, ?> map ? String.valueOf(map.get("reason")) : null;
    }

    /**
     * 代替 RequestContextInterceptor 写入接口元数据，带测试请求头的请求按只记失败处理
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static class FailureOnlyInterceptor implements HandlerInterceptor {

        @Override
        public boolean preHandle(HttpServletRequest request, HttpServletResponse response, Object handler) {
            ApiLogDraft draft = ApiLogDraft.of(request);
            if (draft != null && request.getHeader(FAILURE_ONLY_HEADER) != null) {
                draft.setOperation(FAILURE_ONLY);
            }
            return true;
        }
    }

    /**
     * 用于触发不同请求处理结果的测试控制器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Controller
    static class ProbeController {

        @PostMapping(value = "/probe/sync", produces = MediaType.APPLICATION_JSON_VALUE)
        @ResponseBody
        String sync(@RequestBody String ignored) {
            return SYNC_BODY;
        }

        @GetMapping("/probe/rejected")
        void rejected(HttpServletResponse response) {
            response.setStatus(409);
        }

        @GetMapping("/probe/redirect")
        void redirect(HttpServletResponse response) {
            response.setStatus(302);
            response.setHeader("Location", "/next");
            response.setHeader("Retry-After", "5");
        }

        @GetMapping("/probe/callable")
        @ResponseBody
        Callable<String> callable() {
            return () -> "async-ok";
        }

        @GetMapping("/probe/async-hold")
        void asyncHold(HttpServletRequest request) {
            request.startAsync();
        }

        @GetMapping(value = "/probe/large-json", produces = MediaType.APPLICATION_JSON_VALUE)
        @ResponseBody
        String largeJsonBody() {
            return largeJson();
        }

        @GetMapping("/probe/download")
        void download(HttpServletResponse response) throws IOException {
            response.setContentType("application/octet-stream");
            byte[] payload = downloadBytes();
            for (int offset = 0; offset < payload.length; offset += 256) {
                response.getOutputStream().write(payload, offset, 256);
                response.getOutputStream().flush();
            }
        }

        /**
         * 超过采集上限的 JSON
         *
         * @return {@link String} 正文
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-04
         */
        static String largeJson() {
            return "{\"ok\":true,\"pad\":\"" + "x".repeat(200) + "\"}";
        }

        /**
         * 分片写出的下载正文
         *
         * @return {@code byte} 正文
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-04
         */
        static byte[] downloadBytes() {
            byte[] payload = new byte[2048];
            Arrays.fill(payload, (byte) 'D');
            return payload;
        }
    }
}
