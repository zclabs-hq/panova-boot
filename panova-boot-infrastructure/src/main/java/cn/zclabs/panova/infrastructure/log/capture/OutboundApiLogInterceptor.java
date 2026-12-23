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

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.ThreadContext;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogInstance;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Key;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Read;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.dto.LogHeaderDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogApiDirection;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import lombok.Builder;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpRequestExecution;
import org.springframework.http.client.ClientHttpRequestInterceptor;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;

/**
 * 包装 RestClient 外部调用的响应，在调用方读取时保存不超过采集上限的正文副本，关闭响应时投递接口日志
 * 不预读响应，不关闭时也不会触发关闭路径的日志投递，调用阶段失败则立即记录并重新抛出
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class OutboundApiLogInterceptor implements ClientHttpRequestInterceptor {

    private final ApiPayloadCapturer apiPayloadCapturer;
    private final LogDispatcher logDispatcher;

    private final LogProperties logProperties;

    private final ExceptionLogRecorder exceptionLogRecorder;

    /**
     * 保存调用线程身份并包装出站响应，由调用方关闭响应时记录日志
     * 创建响应包装对象时若读取状态失败，会先关闭原响应再抛出异常
     *
     * @param request   请求
     * @param body      请求体
     * @param execution 执行器
     * @return {@link ClientHttpResponse} 读取时采集正文的响应包装对象，调用方 close 时记录日志
     * @throws IOException 调用失败或读状态失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public @NonNull ClientHttpResponse intercept(@NonNull HttpRequest request, byte @NonNull [] body,
                                                 @NonNull ClientHttpRequestExecution execution) throws IOException {
        Instant startedAt = Instant.now();

        // 1. 提前保存调用线程身份，响应可能在其他线程关闭
        OutboundCall call = new OutboundCall(request, body, startedAt, ThreadContext.capture());

        // 2. 采集缓冲区至少容纳需记录日志的正文长度，业务方仍可读取完整响应
        LogProperties.Api api = logProperties.getCapture().getApi();
        int captureMaxBytes = Math.max(api.getResponseBypassMaxBytes(), api.getResponseBodyMaxBytes());
        try {
            // 响应交由调用方关闭，此处不能使用 try-with-resources
            BodyCaptureResponse response = new BodyCaptureResponse(execution.execute(request, body), captureMaxBytes);
            return new RecordingResponse(response, call);
        } catch (IOException | RuntimeException ex) {
            // 3. 调用或读状态失败时先记录原因再抛
            record(call, ResponseOutcome.failed(ex), Instant.now());
            exceptionLogRecorder.recordOutbound(ex, peerOf(request.getURI()));
            throw ex;
        }
    }

    /**
     * 按已保存身份和响应读取状态构造出站日志，发生时间取调用结束或响应关闭时刻
     * path 不含查询串，peer 仅含主机和显式端口，组装异常只记录不外抛
     *
     * @param call    出站调用
     * @param outcome 响应结果
     * @param endedAt 结束时间，同时写入日志公共信息 occurredAt
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void record(OutboundCall call, ResponseOutcome outcome, Instant endedAt) {
        try {
            HttpRequest request = call.request();
            LogProperties.Api api = logProperties.getCapture().getApi();
            // noinspection resource
            ClientHttpResponse response = outcome.response();

            // 1. 采集请求和响应正文、头与查询参数
            ApiPayloadCapturer.CapturedBody requestBody = apiPayloadCapturer.captureJson(
                call.requestRaw(), contentTypeOf(request.getHeaders()), api.getRequestBodyMaxBytes());
            ApiPayloadCapturer.CapturedBody responseBody = apiPayloadCapturer.captureJson(
                outcome.raw(), outcome.observedBytes(),
                response == null ? null : contentTypeOf(response.getHeaders()), api.getResponseBodyMaxBytes());
            HttpHeaders sourceRequestHeaders = request.getHeaders();
            Map<String, List<String>> requestHeaders = apiPayloadCapturer.headers(
                valuesOf(sourceRequestHeaders), sourceRequestHeaders.headerNames());
            Map<String, List<String>> responseHeaders = response == null
                ? Map.of()
                : apiPayloadCapturer.responseHeaders(valuesOf(response.getHeaders()), response.getHeaders().headerNames());
            Map<String, List<String>> queryParams = apiPayloadCapturer.queryParamsFromRawQuery(request.getURI().getRawQuery());

            Map<String, Object> capture = ApiPayloadCapturer.baseCapture(requestBody, responseBody, requestHeaders, queryParams);
            capture.put(Key.RESPONSE_READ, readMetaOf(outcome));

            // 2. 使用提前保存的调用线程上下文组装日志
            ThreadContext threadContext = call.threadContext();
            logDispatcher.dispatchApi(ApiLogEventDTO.builder()
                .header(LogHeaderDTO.capture(threadContext, endedAt, null))
                .direction(LogApiDirection.OUTBOUND)
                .startedAt(call.startedAt())
                .method(request.getMethod().name())
                .path(request.getURI().getRawPath())
                .peer(peerOf(request.getURI()))
                .httpStatus(outcome.httpStatus())
                .result(outcome.failure() != null ? LogResult.FAILURE : LogResult.ofHttpStatus(outcome.httpStatus()))
                .durationMs(DateTimeUtils.elapsedMillisAsInt(call.startedAt(), endedAt))
                .requestHeaders(requestHeaders)
                .queryParams(queryParams)
                .requestBody(requestBody.text())
                .responseHeaders(responseHeaders)
                .responseBody(responseBody.text())
                .capture(capture)
                .context(LogHeaderDTO.commonContext(threadContext, LogInstance.ID))
                .build());
        } catch (RuntimeException ex) {
            log.error("出站接口日志记录失败", ex);
        }
    }

    /**
     * 记录是否观察到 EOF、未到 EOF 但已读到字节，以及保存的失败异常简单类名
     * partial 为 false 也可能表示响应尚未被读取，不单独证明正文完整
     *
     * @param outcome 响应结果
     * @return {@link Map} 读取状态
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static Map<String, Object> readMetaOf(ResponseOutcome outcome) {
        Map<String, Object> readMeta = new LinkedHashMap<>();
        readMeta.put(Read.EOF, outcome.reachedEof());
        // noinspection resource
        readMeta.put(Read.PARTIAL, outcome.response() != null && !outcome.reachedEof() && outcome.observedBytes() > 0);
        if (outcome.failure() != null) {
            readMeta.put(Read.ERROR, outcome.failure().getClass().getSimpleName());
        }
        return readMeta;
    }

    /**
     * 取外部调用的主机名，显式指定正数端口时附加端口；不包含完整 URL，主机名缺失时返回 null
     *
     * @param uri 请求 URI
     * @return {@link String} 主机名及可选端口
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String peerOf(URI uri) {
        if (uri.getHost() == null) {
            return null;
        }
        return uri.getPort() > 0 ? String.join(Chars.COLON, uri.getHost(), String.valueOf(uri.getPort())) : uri.getHost();
    }

    /**
     * 取 Content-Type 原始值
     *
     * @param headers 头
     * @return {@link String} Content-Type，缺省为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String contentTypeOf(HttpHeaders headers) {
        return headers.getFirst(HttpHeaders.CONTENT_TYPE);
    }

    /**
     * 按头名取多值，缺省为空枚举，供白名单过滤使用
     *
     * @param headers 头
     * @return {@link Function} 头名到多值枚举的映射
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static Function<String, Enumeration<String>> valuesOf(HttpHeaders headers) {
        return name -> Collections.enumeration(Objects.requireNonNullElse(headers.get(name), List.of()));
    }

    /**
     * 出站调用开始时确定的信息，关闭响应时据此记日志
     *
     * @param request       请求
     * @param requestRaw    请求体
     * @param startedAt     开始时间
     * @param threadContext 调用线程的 ThreadContext
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private record OutboundCall(HttpRequest request, byte[] requestRaw, Instant startedAt,
                                ThreadContext threadContext) {
    }

    /**
     * 响应结果；调用失败时没有响应和正文
     *
     * @param response      响应，调用失败为 {@code null}
     * @param raw           已采集的响应正文前缀
     * @param observedBytes 实际读取的响应字节数
     * @param httpStatus    状态码
     * @param failure       失败异常
     * @param reachedEof    是否读到正文结尾
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Builder
    private record ResponseOutcome(ClientHttpResponse response, byte[] raw, long observedBytes,
                                   Integer httpStatus, Throwable failure, boolean reachedEof) {

        /**
         * 调用或读状态失败
         *
         * @param failure 失败异常
         * @return {@link ResponseOutcome} 失败结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private static ResponseOutcome failed(Throwable failure) {
            return ResponseOutcome.builder()
                .failure(failure)
                .build();
        }

        /**
         * 从响应包装对象读取已采集的正文和读取状态
         *
         * @param response 负责采集正文的响应包装对象
         * @return {@link ResponseOutcome} 响应结果
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private static ResponseOutcome of(BodyCaptureResponse response) {
            return ResponseOutcome.builder()
                .response(response)
                .raw(response.capturedBytes())
                .observedBytes(response.observedBytes())
                .httpStatus(response.getStatusCode().value())
                .failure(response.getReadFailure())
                .reachedEof(response.isReachedEof())
                .build();
        }
    }

    /**
     * 关闭时再记日志，避免为了采集先读完整正文
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private final class RecordingResponse implements ClientHttpResponse {

        /**
         * 保留读取状态及正文副本的响应包装对象
         */
        private final BodyCaptureResponse delegate;

        /**
         * 调用开始时保存的出站调用信息
         */
        private final OutboundCall call;

        /**
         * 保证关闭响应时只记录一次出站日志
         */
        private final AtomicBoolean recorded = new AtomicBoolean(false);

        /**
         * 保存负责采集正文的响应包装对象
         *
         * @param delegate 保留读取状态及正文副本的响应包装对象
         * @param call     出站调用
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private RecordingResponse(BodyCaptureResponse delegate, OutboundCall call) {
            this.delegate = delegate;
            this.call = call;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public @NonNull HttpStatusCode getStatusCode() {
            return delegate.getStatusCode();
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public @NonNull String getStatusText() {
            return delegate.getStatusText();
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public @NonNull HttpHeaders getHeaders() {
            return delegate.getHeaders();
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public @NonNull InputStream getBody() throws IOException {
            return delegate.getBody();
        }

        /**
         * 先记录接口日志再关闭原响应
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void close() {
            try {
                if (recorded.compareAndSet(false, true)) {
                    record(call, ResponseOutcome.of(delegate), Instant.now());
                }
            } finally {
                delegate.close();
            }
        }
    }
}
