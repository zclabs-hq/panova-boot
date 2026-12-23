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
import cn.zclabs.panova.common.util.UuidUtils;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarm;
import cn.zclabs.panova.infrastructure.alarm.UntrustedTraceSourceAlarmHook;
import cn.zclabs.panova.infrastructure.web.TraceHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.jspecify.annotations.NullMarked;
import org.slf4j.MDC;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.regex.Pattern;

/**
 * 校验上游追踪值并设置请求、响应和 MDC 中的 traceId，同一请求的再次分派复用原值
 * 未开启入站信任或校验失败时生成新值；来源密钥不匹配时告警，不影响请求
 * 来源密钥只用于决定是否信任追踪值，不用于业务身份认证
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Slf4j
@Component
@RequiredArgsConstructor
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdPropagationFilter extends OncePerRequestFilter {

    /**
     * 入站 traceId 只接受 32 个小写十六进制字符，与 {@link UuidUtils#compactUuid()} 对齐
     *
     * @since 1.0.0 - 2026-05-01
     */
    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[0-9a-f]{32}$");

    /**
     * 首轮 dispatch 决定的 traceId 存放的 request attribute 名称，后续 dispatch 直接沿用
     *
     * @since 1.0.0 - 2026-05-01
     */
    private static final String TRACE_ID_ATTRIBUTE = TraceIdPropagationFilter.class.getName() + ".TRACE_ID";

    private final ObjectProvider<UntrustedTraceSourceAlarmHook> untrustedTraceSourceAlarmHookProvider;

    private final TraceProperties traceProperties;

    /**
     * 读取或生成 TraceId，写入响应头和 MDC
     *
     * @param request     HTTP 请求
     * @param response    HTTP 响应
     * @param filterChain 过滤器链
     * @throws ServletException Servlet 异常
     * @throws IOException      IO 异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    @NullMarked
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
        throws ServletException, IOException {
        String traceId = getOrCreateTraceId(request);

        // 异步返回阶段响应可能已提交，此时不能再写头
        if (!response.isCommitted()) {
            response.setHeader(TraceHeaders.TRACE_ID, traceId);
        }
        MDC.put(ThreadContext.TRACE_ID_MDC_KEY, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(ThreadContext.TRACE_ID_MDC_KEY);
        }
    }

    /**
     * ASYNC dispatch 也进过滤器，让异步返回阶段的日志带上首轮 traceId
     *
     * @return {@code boolean} 固定 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    protected boolean shouldNotFilterAsyncDispatch() {
        return false;
    }

    /**
     * ERROR dispatch 也进过滤器，错误页阶段的日志沿用首轮 traceId
     *
     * @return {@code boolean} 固定 {@code false}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    @Override
    protected boolean shouldNotFilterErrorDispatch() {
        return false;
    }

    /**
     * 首次分派确定 traceId 并写入请求属性，ASYNC、ERROR 分派沿用该值
     *
     * @param request HTTP 请求
     * @return {@link String} 本次请求的 traceId
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private String getOrCreateTraceId(HttpServletRequest request) {
        if (request.getAttribute(TRACE_ID_ATTRIBUTE) instanceof String boundTraceId) {
            return boundTraceId;
        }
        String traceId = acceptOrGenerateTraceId(request);
        request.setAttribute(TRACE_ID_ATTRIBUTE, traceId);
        return traceId;
    }

    /**
     * 根据是否允许入站值、共享密钥和追踪值格式决定 traceId
     * <p>
     * 共享密钥缺失或不匹配、追踪值格式不合法时生成新值，日志不输出密钥内容
     *
     * @param request HTTP 请求
     * @return {@link String} 采信的入站值或新生成的紧凑 UUID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private String acceptOrGenerateTraceId(HttpServletRequest request) {
        // 1. 未开启入站信任时不读上游头，避免直连流量被伪造
        if (!traceProperties.isAcceptInbound()) {
            return UuidUtils.compactUuid();
        }
        String source = request.getHeader(TraceHeaders.TRACE_SOURCE);
        // 没有信赖源头，视为未经代理或浏览器直连
        if (StringUtils.isBlank(source)) {
            log.debug("入站请求未携带信赖源头，自生成 traceId, method={}, path={}", request.getMethod(), request.getRequestURI());
            return UuidUtils.compactUuid();
        }

        // 2. 密钥不一致按未信任处理并告警，日志和告警都不带任何头值
        if (!MessageDigest.isEqual(
            source.getBytes(StandardCharsets.UTF_8),
            traceProperties.getInboundSecret().getBytes(StandardCharsets.UTF_8))) {
            log.warn("入站信赖源密钥比对失败，自生成 traceId, remoteAddr={}, method={}, path={}, traceHeaderPresent={}",
                request.getRemoteAddr(), request.getMethod(), request.getRequestURI(),
                StringUtils.isNotBlank(request.getHeader(TraceHeaders.TRACE_ID)));
            notifyAlarm(request);
            return UuidUtils.compactUuid();
        }
        String inboundTraceId = request.getHeader(TraceHeaders.TRACE_ID);

        // 3. 格式不合法即使来源可信也不采信，避免脏值进入 MDC
        if (StringUtils.isBlank(inboundTraceId) || !TRACE_ID_PATTERN.matcher(inboundTraceId).matches()) {
            log.debug("入站 traceId 格式不合法，自生成, method={}, path={}", request.getMethod(), request.getRequestURI());
            return UuidUtils.compactUuid();
        }
        // 来源可信且格式合法，沿用上游 traceId
        return inboundTraceId;
    }

    /**
     * 在请求线程中组装告警内容后交给告警回调；告警在异步线程判断场景和冷却期，这里不访问 Redis，失败只打日志
     *
     * @param request HTTP 请求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-01
     */
    private void notifyAlarm(HttpServletRequest request) {
        UntrustedTraceSourceAlarmHook hook = untrustedTraceSourceAlarmHookProvider.getIfAvailable();
        if (hook == null) {
            return;
        }
        try {
            hook.alarm(new UntrustedTraceSourceAlarm(request.getRemoteAddr(),
                "%s %s".formatted(request.getMethod(), request.getRequestURI()), Instant.now()));
        } catch (RuntimeException error) {
            log.warn("traceId 来源告警提交失败: remoteAddr={}, errorType={}",
                request.getRemoteAddr(), error.getClass().getSimpleName(), error);
        }
    }
}
