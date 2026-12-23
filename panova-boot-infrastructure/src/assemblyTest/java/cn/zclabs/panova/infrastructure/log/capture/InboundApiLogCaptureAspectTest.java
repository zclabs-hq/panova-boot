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

import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Reason;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.reflect.MethodSignature;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.core.io.InputStreamSource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpEntity;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.ui.Model;
import org.springframework.ui.ModelMap;
import org.springframework.validation.Errors;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.bind.support.SessionStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.context.request.async.WebAsyncTask;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.util.UriComponentsBuilder;
import reactor.core.publisher.FakeMono;
import tools.jackson.databind.json.JsonMapper;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.security.Principal;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionStage;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.withSettings;

/**
 * 接口日志切面过滤参数、提取业务码，把采集结果写入接口日志草稿，不投递日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@ExtendWith(MockitoExtension.class)
class InboundApiLogCaptureAspectTest {

    @Mock
    private ProceedingJoinPoint joinPoint;

    @Mock
    private MethodSignature signature;

    /**
     * 测试请求，保存上下文属性并模拟请求分派
     */
    private MockHttpServletRequest request;
    /**
     * 访问日志过滤器为测试请求新建的接口日志草稿
     */
    private ApiLogDraft draft;
    /**
     * 被测接口日志切面，验证正文采集和排除规则
     */
    private InboundApiLogCaptureAspect aspect;

    @BeforeEach
    void setUp() {
        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        draft = ApiLogDraft.start(request, null);
        aspect = new InboundApiLogCaptureAspect(new ApiPayloadCapturer(new LogProperties(), JsonMapper.builder().build()));
    }

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void filtersServletAndMultipartArgsAndSavesBizCode() throws Throwable {
        Map<String, Object> dto = new LinkedHashMap<>();
        dto.put("name", "zhang");
        dto.put("password", "p@ss-secret-1");
        MultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", new byte[] {1, 2, 3});
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"dto", "file", "request"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {dto, file, request});
        when(joinPoint.proceed()).thenReturn(R.fail(ResultCode.BAD_REQUEST, "rejected"));

        Object result = aspect.around(joinPoint);

        assertTrue(result instanceof R<?>);
        assertTrue(draft.isEnteredController());
        assertEquals("40000", draft.getBizCode());
        String requestBody = bodyText(draft.getRequestBody());
        assertFalse(requestBody.contains("p@ss-secret-1"));
        assertTrue(requestBody.contains("zhang"));
        assertTrue(requestBody.contains("avatar.png"));
        assertFalse(requestBody.contains("\"file\""));
        String responseBody = bodyText(draft.getResponseBody());
        assertTrue(responseBody.contains("40000"));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(request));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(file));
    }

    @Test
    void exceptionKeepsRequestBodyAndDoesNotInventResponse() throws Throwable {
        Map<String, Object> dto = Map.of("name", "zhang");
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"dto", "file", "request"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {dto, null, request});
        when(joinPoint.proceed()).thenThrow(new IllegalStateException("boom"));

        assertThrows(IllegalStateException.class, () -> aspect.around(joinPoint));
        assertTrue(bodyText(draft.getRequestBody()).contains("zhang"));
        assertNull(bodyText(draft.getResponseBody()));
        assertNull(draft.getBizCode());
    }

    @Test
    void captureFailureKeepsBusinessResultAndSavesCaptureFailed() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        when(capturer.captureRequestObject(any(), any())).thenThrow(new IllegalStateException("cycle"));
        when(capturer.captureResponseObject(any(), any())).thenThrow(new IllegalStateException("cycle"));
        aspect = new InboundApiLogCaptureAspect(capturer);
        R<Void> ok = R.ok();
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"dto"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {Map.of("name", "zhang")});
        when(joinPoint.proceed()).thenReturn(ok);

        Object result = aspect.around(joinPoint);

        assertSame(ok, result);
        assertNull(bodyText(draft.getRequestBody()));
        Map<String, Object> requestMeta = bodyMeta(draft.getRequestBody());
        assertEquals("SKIPPED", requestMeta.get("status"));
        assertEquals(Reason.CAPTURE_FAILED, requestMeta.get("reason"));
        Map<String, Object> responseMeta = bodyMeta(draft.getResponseBody());
        assertEquals("SKIPPED", responseMeta.get("status"));
        assertEquals(Reason.CAPTURE_FAILED, responseMeta.get("reason"));
    }

    @Test
    void noBodyModeKeepsBizCodeWithoutSerializingBodies() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        aspect = new InboundApiLogCaptureAspect(capturer);
        draft.setOperation(new ApiOperationMetadata("查询我的工作上下文", List.of(), ApiLogMode.NO_BODY));
        R<String> ok = R.ok("large-context");
        when(joinPoint.proceed()).thenReturn(ok);

        assertSame(ok, aspect.around(joinPoint));

        verifyNoInteractions(capturer);
        assertEquals(String.valueOf(ResultCode.SUCCESS.getCode()), draft.getBizCode());
        assertNull(bodyText(draft.getRequestBody()));
        assertNull(bodyText(draft.getResponseBody()));
        Map<String, Object> requestMeta = bodyMeta(draft.getRequestBody());
        assertEquals("SKIPPED", requestMeta.get("status"));
        assertEquals(Reason.NO_BODY, requestMeta.get("reason"));
        Map<String, Object> responseMeta = bodyMeta(draft.getResponseBody());
        assertEquals("SKIPPED", responseMeta.get("status"));
        assertEquals(Reason.NO_BODY, responseMeta.get("reason"));
    }

    @Test
    void buildRequestPayloadDropsExcludedTypes() {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"dto", "file", "request"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {Map.of("name", "zhang"), null, request});
        Object payload = aspect.buildRequestPayload(joinPoint);
        assertEquals(Map.of("dto", Map.of("name", "zhang")), payload);
    }

    @Test
    void buildRequestPayloadAlwaysWrapsSingleParameter() {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"password"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {"p@ss-secret-1"});
        assertEquals(Map.of("password", "p@ss-secret-1"), aspect.buildRequestPayload(joinPoint));
    }

    @Test
    void deferredResultIsSkippedAsAsyncInsteadOfObjectSnapshot() throws Throwable {
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        DeferredResult<String> deferred = new DeferredResult<>();
        when(joinPoint.proceed()).thenReturn(deferred);

        assertSame(deferred, aspect.around(joinPoint));
        Map<String, Object> responseMeta = bodyMeta(draft.getResponseBody());
        assertEquals("SKIPPED", responseMeta.get("status"));
        assertEquals("async", responseMeta.get("reason"));
    }

    @Test
    void skipsAsyncResponseWrappers() {
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse(new DeferredResult<>()));
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse(CompletableFuture.completedFuture("ok")));
        assertTrue(InboundApiLogCaptureAspect.isAsyncResponse(new DeferredResult<>()));
        assertTrue(InboundApiLogCaptureAspect.isAsyncResponse(new WebAsyncTask<>(() -> "ok")));
        assertFalse(InboundApiLogCaptureAspect.isAsyncResponse(new byte[] {1}));
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse(new byte[] {1}));
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse((StreamingResponseBody) outputStream -> {
        }));
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse(new ResponseBodyEmitter()));
        assertTrue(InboundApiLogCaptureAspect.isAsyncResponse(new FakeMono()));
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse(new FakeMono()));
        assertFalse(InboundApiLogCaptureAspect.isSkippedResponse(null));
        assertFalse(InboundApiLogCaptureAspect.isAsyncResponse(null));
    }

    @Test
    void resourceWithCompletionStageIsSkippedAsAsync() throws Throwable {
        Resource asyncResource = mock(Resource.class, withSettings().extraInterfaces(CompletionStage.class));
        assertTrue(InboundApiLogCaptureAspect.isSkippedResponse(asyncResource));
        assertTrue(InboundApiLogCaptureAspect.isAsyncResponse(asyncResource));
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        when(joinPoint.proceed()).thenReturn(asyncResource);

        assertSame(asyncResource, aspect.around(joinPoint));
        Map<String, Object> responseMeta = bodyMeta(draft.getResponseBody());
        assertEquals("SKIPPED", responseMeta.get("status"));
        assertEquals("async", responseMeta.get("reason"));
    }

    @Test
    void emptyArgsYieldNoRequestPayload() {
        when(joinPoint.getArgs()).thenReturn(null);
        assertNull(aspect.buildRequestPayload(joinPoint));
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        assertNull(aspect.buildRequestPayload(joinPoint));
    }

    @Test
    void payloadKeepsEmptyStringZeroFalseAndEmptyList() {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"text", "count", "flag", "items"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {"", 0, false, List.of()});
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        assertEquals("", payload.get("text"));
        assertEquals(0, payload.get("count"));
        assertEquals(Boolean.FALSE, payload.get("flag"));
        assertEquals(List.of(), payload.get("items"));
    }

    @Test
    void parameterNamesStayBoundToOriginalIndex() {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"only"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {"a", "b"});
        LinkedHashMap<String, Object> expected = new LinkedHashMap<>();
        expected.put("only", "a");
        expected.put("arg1", "b");
        assertEquals(expected, aspect.buildRequestPayload(joinPoint));

        when(signature.getParameterNames()).thenReturn(null);
        assertEquals(Map.of("arg0", "a", "arg1", "b"), aspect.buildRequestPayload(joinPoint));

        when(signature.getParameterNames()).thenReturn(new String[] {"a", "b"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {null, request, "kept"});
        assertEquals(Map.of("arg2", "kept"), aspect.buildRequestPayload(joinPoint));
    }

    @Test
    void nullAndDuplicateParameterNamesKeepLinkedHashMapRules() {
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {null, "b"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {"x", "y"});
        @SuppressWarnings("unchecked")
        Map<String, Object> withNullName = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        assertEquals("x", withNullName.get(null));
        assertEquals("y", withNullName.get("b"));

        when(signature.getParameterNames()).thenReturn(new String[] {"p", "q", "p"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {"first", "mid", "last"});
        @SuppressWarnings("unchecked")
        Map<String, Object> duplicated = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        assertEquals("last", duplicated.get("p"));
        assertEquals("mid", duplicated.get("q"));
        assertEquals(List.of("p", "q"), List.copyOf(duplicated.keySet()));
    }

    @Test
    void filenamesOverwriteSameNamedBusinessParameter() {
        MultipartFile file = new MockMultipartFile("file", "avatar.png", "image/png", new byte[] {1});
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"filenames", "file"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {"business", file});
        @SuppressWarnings("unchecked")
        Map<String, Object> payload = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        assertEquals(List.of("avatar.png"), payload.get("filenames"));
        assertEquals(1, payload.size());
    }

    @Test
    void collectFilenamesKeepsNullNameAndMixedListRules() {
        MultipartFile named = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});
        MultipartFile nameless = mock(MultipartFile.class);
        when(nameless.getOriginalFilename()).thenReturn(null);
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"file"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {nameless});
        @SuppressWarnings("unchecked")
        Map<String, Object> namelessPayload = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        List<String> namelessOnly = new ArrayList<>();
        namelessOnly.add(null);
        assertEquals(namelessOnly, namelessPayload.get("filenames"));

        List<Object> mixed = new ArrayList<>();
        mixed.add(named);
        mixed.add("plain");
        mixed.add(nameless);
        mixed.add(null);
        when(signature.getParameterNames()).thenReturn(new String[] {"files"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {mixed});
        @SuppressWarnings("unchecked")
        Map<String, Object> mixedPayload = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        List<String> mixedNames = new ArrayList<>();
        mixedNames.add("a.png");
        mixedNames.add(null);
        assertEquals(mixedNames, mixedPayload.get("filenames"));

        when(joinPoint.getArgs()).thenReturn(new Object[] {List.of()});
        assertEquals(Map.of("files", List.of()), aspect.buildRequestPayload(joinPoint));

        List<Object> firstNull = new ArrayList<>();
        firstNull.add(null);
        firstNull.add(named);
        when(joinPoint.getArgs()).thenReturn(new Object[] {firstNull});
        assertSame(firstNull, ((Map<?, ?>) aspect.buildRequestPayload(joinPoint)).get("files"));

        when(joinPoint.getArgs()).thenReturn(new Object[] {new MultipartFile[0]});
        assertNull(aspect.buildRequestPayload(joinPoint));
        when(joinPoint.getArgs()).thenReturn(new Object[] {new MultipartFile[] {null, null}});
        assertNull(aspect.buildRequestPayload(joinPoint));
    }

    @Test
    void httpEntityEmptyBodyIsSkippedAndWrappedFileIsNotRecollected() {
        MultipartFile file = new MockMultipartFile("file", "a.png", "image/png", new byte[] {1});
        when(joinPoint.getSignature()).thenReturn(signature);
        when(signature.getParameterNames()).thenReturn(new String[] {"entity", "dto"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {HttpEntity.EMPTY, Map.of("name", "zhang")});
        assertEquals(Map.of("dto", Map.of("name", "zhang")), aspect.buildRequestPayload(joinPoint));

        when(signature.getParameterNames()).thenReturn(new String[] {"entity"});
        when(joinPoint.getArgs()).thenReturn(new Object[] {new HttpEntity<>(file)});
        @SuppressWarnings("unchecked")
        Map<String, Object> wrappedFile = (Map<String, Object>) aspect.buildRequestPayload(joinPoint);
        assertSame(file, wrappedFile.get("entity"));
        assertFalse(wrappedFile.containsKey("filenames"));
    }

    @Test
    void excludedArgTypesStayCompleteAndNullIsNotExcluded() {
        assertFalse(InboundApiLogCaptureAspect.isExcludedArg(null));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(request));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(ServletResponse.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(Errors.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(Principal.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(Locale.CHINA));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(Model.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(new ModelMap()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(InputStream.nullInputStream()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(OutputStream.nullOutputStream()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(Reader.nullReader()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(Writer.nullWriter()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(HttpSession.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(TimeZone.getDefault()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(ZoneId.systemDefault()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(WebRequest.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(UriComponentsBuilder.newInstance()));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(SessionStatus.class)));
        assertTrue(InboundApiLogCaptureAspect.isExcludedArg(mock(InputStreamSource.class)));
    }

    @Test
    void nullResultSavesEmptyWithoutCaptureObject() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        aspect = new InboundApiLogCaptureAspect(capturer);
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        when(joinPoint.proceed()).thenReturn(null);

        assertNull(aspect.around(joinPoint));
        verify(capturer, never()).captureRequestObject(any(), any());
        verify(capturer, never()).captureResponseObject(any(), any());
        Map<String, Object> responseMeta = bodyMeta(draft.getResponseBody());
        assertEquals("EMPTY", responseMeta.get("status"));
    }

    @Test
    void responseEntityNullBodyStillCallsCaptureObject() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        when(capturer.captureResponseObject(isNull(), any())).thenReturn(ApiPayloadCapturer.empty());
        aspect = new InboundApiLogCaptureAspect(capturer);
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        when(joinPoint.proceed()).thenReturn(ResponseEntity.ok().build());

        aspect.around(joinPoint);
        verify(capturer).captureResponseObject(isNull(), any());
    }

    @Test
    void responseEntityContentTypeTakesPrecedenceOverServletResponse() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        when(capturer.captureResponseObject(any(), any())).thenReturn(ApiPayloadCapturer.empty());
        aspect = new InboundApiLogCaptureAspect(capturer);
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setContentType(MediaType.TEXT_PLAIN_VALUE);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
        Map<String, Object> body = Map.of("ok", true);
        when(joinPoint.proceed()).thenReturn(ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON).body(body));

        aspect.around(joinPoint);

        verify(capturer).captureResponseObject(body, MediaType.APPLICATION_JSON_VALUE);
    }

    @Test
    void responseEntityWithoutContentTypeUsesServletResponseHeader() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        when(capturer.captureResponseObject(any(), any())).thenReturn(ApiPayloadCapturer.empty());
        aspect = new InboundApiLogCaptureAspect(capturer);
        MockHttpServletResponse response = new MockHttpServletResponse();
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request, response));
        Map<String, Object> body = Map.of("ok", true);
        when(joinPoint.proceed()).thenReturn(ResponseEntity.ok(body));

        aspect.around(joinPoint);

        verify(capturer).captureResponseObject(body, MediaType.APPLICATION_JSON_VALUE);
    }

    @Test
    void missingResponseContentTypeDoesNotUseRequestContentType() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        when(capturer.captureResponseObject(any(), any())).thenReturn(ApiPayloadCapturer.empty());
        aspect = new InboundApiLogCaptureAspect(capturer);
        request.setContentType(MediaType.APPLICATION_OCTET_STREAM_VALUE);
        Map<String, Object> body = Map.of("ok", true);
        when(joinPoint.proceed()).thenReturn(body);

        aspect.around(joinPoint);

        verify(capturer).captureResponseObject(body, null);
    }

    @Test
    void requestWithoutDraftSkipsCapture() throws Throwable {
        ApiPayloadCapturer capturer = mock(ApiPayloadCapturer.class);
        aspect = new InboundApiLogCaptureAspect(capturer);
        // 过滤器排除的路径和任务执行器协议没有草稿
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        R<Void> expected = R.ok();
        when(joinPoint.proceed()).thenReturn(expected);

        assertSame(expected, aspect.around(joinPoint));

        assertFalse(draft.isEnteredController());
        verifyNoInteractions(capturer);
    }

    @Test
    void callableCollectsAfterSuccessAndRethrowsBusinessException() throws Throwable {
        when(joinPoint.getArgs()).thenReturn(new Object[0]);
        Callable<String> succeeding = () -> "ok";
        when(joinPoint.proceed()).thenReturn(succeeding);

        Object wrapped = aspect.around(joinPoint);
        assertInstanceOf(Callable.class, wrapped);
        assertNull(bodyText(draft.getResponseBody()));
        assertEquals("ok", ((Callable<?>) wrapped).call());
        assertTrue(bodyText(draft.getResponseBody()).contains("ok"));

        request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        draft = ApiLogDraft.start(request, null);
        Callable<String> failing = () -> {
            throw new IllegalStateException("biz");
        };
        when(joinPoint.proceed()).thenReturn(failing);
        Object wrappedFail = aspect.around(joinPoint);
        assertThrows(IllegalStateException.class, () -> ((Callable<?>) wrappedFail).call());
        assertNull(bodyText(draft.getResponseBody()));
    }

    @Test
    void missingWebContextProceedsWithoutSaving() throws Throwable {
        RequestContextHolder.resetRequestAttributes();
        Object ok = new Object();
        when(joinPoint.proceed()).thenReturn(ok);
        assertSame(ok, aspect.around(joinPoint));
    }

    /**
     * 探针控制器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @RestController
    static class ProbeController {

        @PostMapping("/probe")
        R<Void> create(Map<String, Object> dto, MultipartFile file, HttpServletRequest request) {
            return R.ok();
        }
    }
    /**
     * 读取草稿中采集结果的正文，未写入时为空
     *
     * @param body 采集结果
     * @return {@link String} 正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static String bodyText(ApiPayloadCapturer.CapturedBody body) {
        return body == null ? null : body.text();
    }

    /**
     * 读取草稿中采集结果的元数据，未写入时为空
     *
     * @param body 采集结果
     * @return {@link Map} 元数据
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static Map<String, Object> bodyMeta(ApiPayloadCapturer.CapturedBody body) {
        return body == null ? null : body.meta();
    }
}
