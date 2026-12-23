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

import cn.zclabs.panova.common.context.OriginContext;
import cn.zclabs.panova.common.context.OriginContextHolder;
import cn.zclabs.panova.common.util.DateTimeUtils;
import cn.zclabs.panova.infrastructure.job.JobProtocolPathMatcher;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Key;
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Reason;
import cn.zclabs.panova.infrastructure.web.IpUtils;
import cn.zclabs.panova.plugins.log.storage.api.dto.ApiLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogApiDirection;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogResult;
import jakarta.servlet.AsyncEvent;
import jakarta.servlet.AsyncListener;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.NullMarked;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerMapping;

import java.io.IOException;
import java.time.Instant;
import java.util.*;
import java.util.concurrent.atomic.AtomicReference;

/**
 * 在请求开始时建立日志草稿，结束时补齐结果并写入一次，包含未进入控制器的请求
 * 正文由切面或异常处理器采集，同步与异步处理共用草稿的写入标记
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE + HttpAccessLogFilter.ORDER_AFTER_HIGHEST)
public class HttpAccessLogFilter extends OncePerRequestFilter {

    /**
     * 排在最高优先级之后的偏移，避开更靠前的安全与 Trace 过滤器
     *
     * @since 1.0.0 - 2026-05-03
     */
    static final int ORDER_AFTER_HIGHEST = 10;

    /**
     * 接口日志路由模板的字符上限
     *
     * @since 1.0.0 - 2026-05-03
     */
    private static final int ROUTE_MAX_CHARS = 512;

    /**
     * 识别客户端主动断开连接的异常类名后缀
     */
    private static final String CLIENT_ABORT_SUFFIX = "ClientAbortException";

    private final ApiPayloadCapturer apiPayloadCapturer;
    private final LogDispatcher logDispatcher;

    private final LogProperties logProperties;

    /**
     * 异步返回阶段再进过滤器收尾
     *
     * @return {@code boolean} 固定 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    /**
     * 过滤不需要记录接口日志的路径
     *
     * @param request HTTP 请求
     * @return {@code boolean} 是否跳过该请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (JobProtocolPathMatcher.matches(request)) {
            return true;
        }
        return startsWithAny(request.getRequestURI(), logProperties.getHttp().getExcludedPathPrefixes());
    }

    /**
     * 设置执行入口后执行后续过滤器链，结束时写入接口日志并清理执行入口
     * 异步只注册完成回调，请求完成后写入
     *
     * @param request     HTTP 请求
     * @param response    HTTP 响应
     * @param filterChain 过滤器链
     * @throws ServletException Servlet 异常
     * @throws IOException      IO 异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    @NullMarked
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        // 1. 先设置执行入口再建草稿；异步再次分派时沿用首轮的草稿
        OriginContextHolder.set(OriginContext.web());
        if (ApiLogDraft.of(request) == null) {
            ApiLogDraft.start(request, IpUtils.getClientIp(request));
        }

        // 2. 执行后续过滤器链；正文由切面写入草稿，这里不包装请求和响应
        Throwable failure = null;
        try {
            filterChain.doFilter(request, response);
        } catch (Throwable ex) {
            failure = ex;
            throw ex;
        } finally {
            // 3. 异步请求注册完成回调，等异步结束再收尾；同步请求直接收尾，最后清理执行入口
            try {
                if (request.isAsyncStarted() && request.getAsyncContext() != null) {
                    request.getAsyncContext().addListener(new AccessLogAsyncListener(request, response, failure));
                } else {
                    finishOnce(request, response, failure);
                }
            } finally {
                OriginContextHolder.clear();
            }
        }
    }

    /**
     * 取得草稿写入权后记录一次接口日志，写入失败不重试
     * FAILURE_ONLY 模式下，成功或客户端主动断开时不写
     *
     * @param request  请求
     * @param response 响应
     * @param failure  失败异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void finishOnce(HttpServletRequest request, HttpServletResponse response, Throwable failure) {
        // 1. 同一请求只写一次，避免同步处理和异步完成回调重复记录
        ApiLogDraft draft = ApiLogDraft.of(request);
        if (draft == null || !draft.tryFinish()) {
            return;
        }

        // 2. 只记失败的接口，成功和客户端断开都不是要排查的情况
        if (draft.getOperation().logMode() == ApiLogMode.FAILURE_ONLY) {
            LogResult result = resultOf(failure, response.getStatus());
            if (result == LogResult.SUCCESS || result == LogResult.CANCELLED) {
                return;
            }
        }

        // 3. 写入失败不掩盖请求处理时的业务异常
        try {
            recordApiLog(request, response, draft, Instant.now(), failure);
        } catch (Exception ex) {
            log.error("接口日志记录失败", ex);
        }
    }

    /**
     * 补齐状态码、耗时和请求结束时间后投递日志，路径不含查询参数
     * 路由模板只取框架匹配值并按上限截断，缺失时为空，{@code peer} 固定为空
     *
     * @param request  请求
     * @param response 响应
     * @param draft    接口日志草稿
     * @param endedAt  请求结束时间，同时作为日志发生时间
     * @param failure  失败异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void recordApiLog(HttpServletRequest request, HttpServletResponse response, ApiLogDraft draft,
                              Instant endedAt, Throwable failure) {
        // 1. 读取切面保存的请求和响应正文，并按 Content-Type 白名单再次过滤
        boolean entered = draft.isEnteredController();
        ApiPayloadCapturer.CapturedBody requestBody = checkedBody(
            draft.getRequestBody(), entered, request.getContentType());
        ApiPayloadCapturer.CapturedBody responseBody = checkedBody(
            draft.getResponseBody(), entered, response.getContentType());

        // 2. 采集并脱敏请求头、响应头和查询参数
        Map<String, List<String>> requestHeaders = apiPayloadCapturer.headers(
            request::getHeaders, Collections.list(request.getHeaderNames()));
        Map<String, List<String>> responseHeaders = apiPayloadCapturer.responseHeaders(
            name -> Collections.enumeration(response.getHeaders(name)), response.getHeaderNames());
        Map<String, List<String>> queryParams = apiPayloadCapturer.queryParamsFromRawQuery(request.getQueryString());

        // 3. 组装采集信息；未进入控制器时补充原因，说明正文为何缺失
        Map<String, Object> capture = ApiPayloadCapturer.baseCapture(requestBody, responseBody, requestHeaders, queryParams);
        if (!entered) {
            capture.put(Key.REASON, Reason.NOT_ENTERED_CONTROLLER);
        }

        // 4. 日志头沿用草稿中最后一次生成的版本，发生时间改为请求结束时间
        ApiOperationMetadata operation = draft.getOperation();
        Object routeAttribute = request.getAttribute(HandlerMapping.BEST_MATCHING_PATTERN_ATTRIBUTE);
        String route = routeAttribute == null ? null : StringUtils.truncate(routeAttribute.toString(), ROUTE_MAX_CHARS);
        logDispatcher.dispatchApi(ApiLogEventDTO.builder()
            .header(draft.getHeader().withOccurredAt(endedAt))
            .actionName(operation.actionName())
            .permissionCodes(operation.permissionCodes())
            .direction(LogApiDirection.INBOUND)
            .startedAt(draft.getStartedAt())
            .method(request.getMethod())
            .path(request.getRequestURI())
            .route(route)
            .httpStatus(response.getStatus())
            .bizCode(draft.getBizCode())
            .result(resultOf(failure, response.getStatus()))
            .durationMs(DateTimeUtils.elapsedMillisAsInt(draft.getStartedAt(), endedAt))
            .requestHeaders(requestHeaders)
            .queryParams(queryParams)
            .requestBody(requestBody.text())
            .responseHeaders(responseHeaders)
            .responseBody(responseBody.text())
            .capture(capture)
            .context(draft.getContext())
            .build());
    }

    /**
     * 对切面或异常处理器保存的正文复核 Content-Type
     * 没有保存结果时按是否进入控制器给出默认采集状态，该状态不代表原 HTTP 正文为空
     *
     * @param captured    已保存的采集结果，可为空
     * @param entered     是否进入控制器方法
     * @param contentType 正文对应的 Content-Type
     * @return {@link ApiPayloadCapturer.CapturedBody} 复核后的采集结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private ApiPayloadCapturer.CapturedBody checkedBody(ApiPayloadCapturer.CapturedBody captured,
                                                        boolean entered, String contentType) {
        ApiPayloadCapturer.CapturedBody body = captured != null ? captured
            : entered ? ApiPayloadCapturer.empty() : ApiPayloadCapturer.notEntered();
        return apiPayloadCapturer.enforceAllowedContentType(body, contentType);
    }

    /**
     * 请求路径是否命中任一前缀
     *
     * @param requestUri 请求路径
     * @param prefixes   路径前缀
     * @return {@code boolean} 命中为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static boolean startsWithAny(String requestUri, Collection<String> prefixes) {
        return prefixes.stream().anyMatch(requestUri::startsWith);
    }

    /**
     * 有异常时优先按异常判定结果，只有外层异常类名匹配客户端断连后缀时记为取消
     * 不检查原因链，没有异常时使用 HTTP 状态码
     *
     * @param failure    失败异常
     * @param httpStatus HTTP 状态
     * @return {@link LogResult} 结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static LogResult resultOf(Throwable failure, Integer httpStatus) {
        if (failure == null) {
            return LogResult.ofHttpStatus(httpStatus);
        }
        return failure.getClass().getName().endsWith(CLIENT_ABORT_SUFFIX) ? LogResult.CANCELLED : LogResult.FAILURE;
    }

    /**
     * 异步请求直接完成、没有再次进入过滤器时，也能通过完成回调写入接口日志
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private final class AccessLogAsyncListener implements AsyncListener {

        /**
         * 异步请求完成时读取路径、草稿和请求头的原请求
         */
        private final HttpServletRequest request;

        /**
         * 异步请求完成时读取最终状态码的原响应
         */
        private final HttpServletResponse response;

        /**
         * 注册异步收尾时已知的处理异常
         */
        private final Throwable failure;

        /**
         * 异步超时或错误回调暂存的异常，交由完成回调统一记录
         */
        private final AtomicReference<Throwable> deferredFailure = new AtomicReference<>();

        /**
         * 保存异步处理开始时的请求、响应和已知异常，供完成回调使用
         *
         * @param request  请求
         * @param response 响应
         * @param failure  进入异步前的异常
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private AccessLogAsyncListener(HttpServletRequest request, HttpServletResponse response, Throwable failure) {
            this.request = request;
            this.response = response;
            this.failure = failure;
        }

        /**
         * 依次选择超时或错误回调暂存的异常、完成事件异常、进入异步前异常，再尝试收尾
         *
         * @param event 异步完成事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void onComplete(AsyncEvent event) {
            finishOnce(request, response, ObjectUtils.firstNonNull(deferredFailure.get(), event.getThrowable(), failure));
        }

        /**
         * 暂存异步超时原因，缺少事件异常时使用占位异常，不在此记录日志或修改响应
         *
         * @param event 异步超时事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void onTimeout(AsyncEvent event) {
            rememberAsyncFailure(event.getThrowable());
        }

        /**
         * 暂存异步错误原因，保留最先收到的异常，交给完成回调收尾
         *
         * @param event 异步错误事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void onError(AsyncEvent event) {
            rememberAsyncFailure(event.getThrowable());
        }

        /**
         * 请求开启新一轮异步处理时，将当前监听器注册到新的异步上下文
         *
         * @param event 新一轮异步开始事件
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public void onStartAsync(AsyncEvent event) {
            event.getAsyncContext().addListener(this);
        }

        /**
         * 超时或出错时只保存异常，留到完成回调统一记录，避免提前提交业务响应
         *
         * @param eventFailure 事件异常，超时时常为 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private void rememberAsyncFailure(Throwable eventFailure) {
            Throwable remembered = Objects.requireNonNullElseGet(eventFailure, () -> new IllegalStateException("异步超时或错误"));
            deferredFailure.compareAndSet(null, remembered);
        }
    }
}
