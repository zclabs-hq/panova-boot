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
import cn.zclabs.panova.infrastructure.log.capture.ApiCaptureConstants.Reason;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import jakarta.servlet.ServletRequest;
import jakarta.servlet.ServletResponse;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ArrayUtils;
import org.aspectj.lang.ProceedingJoinPoint;
import org.aspectj.lang.annotation.Around;
import org.aspectj.lang.annotation.Aspect;
import org.aspectj.lang.annotation.Pointcut;
import org.aspectj.lang.reflect.MethodSignature;
import org.springframework.core.io.InputStreamSource;
import org.springframework.core.io.Resource;
import org.springframework.http.HttpEntity;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Component;
import org.springframework.ui.Model;
import org.springframework.ui.ModelMap;
import org.springframework.validation.Errors;
import org.springframework.web.bind.support.SessionStatus;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.context.request.async.DeferredResult;
import org.springframework.web.context.request.async.WebAsyncTask;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;
import org.springframework.web.util.UriComponentsBuilder;

import java.io.InputStream;
import java.io.OutputStream;
import java.io.Reader;
import java.io.Writer;
import java.security.Principal;
import java.time.ZoneId;
import java.util.*;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletionStage;

/**
 * 采集控制器入参和返回对象的脱敏快照及业务码，保存到 {@link ApiLogDraft}
 * 请求结束后由 {@link HttpAccessLogFilter} 统一写入日志
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Slf4j
@Aspect
@Component
@RequiredArgsConstructor
public class InboundApiLogCaptureAspect {

    /**
     * Servlet、Spring MVC 注入的辅助参数，不作为业务正文采集
     */
    private static final List<Class<?>> EXCLUDED_ARG_TYPES = List.of(
        ServletRequest.class,
        ServletResponse.class,
        Errors.class,
        Principal.class,
        Locale.class,
        Model.class,
        ModelMap.class,
        InputStream.class,
        OutputStream.class,
        Reader.class,
        Writer.class,
        HttpSession.class,
        TimeZone.class,
        ZoneId.class,
        WebRequest.class,
        UriComponentsBuilder.class,
        SessionStatus.class,
        InputStreamSource.class
    );

    /**
     * 二进制或流式响应，跳过对象序列化以免读取资源或启动输出流
     */
    private static final List<Class<?>> SKIPPED_RESPONSE_TYPES = List.of(
        Resource.class,
        byte[].class,
        InputStream.class,
        StreamingResponseBody.class,
        ResponseBodyEmitter.class
    );

    /**
     * 尚未包含最终正文的异步返回类型
     */
    private static final List<Class<?>> ASYNC_RESPONSE_TYPES = List.of(
        DeferredResult.class,
        WebAsyncTask.class,
        CompletionStage.class
    );

    /**
     * Reactor 发布者按类名前缀识别，避免引入 reactor 依赖
     */
    private static final String REACTOR_PUBLISHER_PREFIX = "reactor.core.publisher.";

    /**
     * 上传文件名在请求数据中的字段名，覆盖同名业务参数
     */
    private static final String FILENAMES_PARAMETER = "filenames";

    private final ApiPayloadCapturer apiPayloadCapturer;

    /**
     * 匹配返回响应正文的 HTTP 控制器方法，包括继承的通用 CRUD 接口，供 {@link #around(ProceedingJoinPoint)} 使用
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Pointcut("("
        + "@target(org.springframework.web.bind.annotation.RestController)"
        + " || @within(org.springframework.web.bind.annotation.ResponseBody)"
        + " || (@target(org.springframework.stereotype.Controller)"
        + " && @annotation(org.springframework.web.bind.annotation.ResponseBody))"
        + ") && ("
        + "@annotation(org.springframework.web.bind.annotation.RequestMapping)"
        + " || @annotation(org.springframework.web.bind.annotation.GetMapping)"
        + " || @annotation(org.springframework.web.bind.annotation.PostMapping)"
        + " || @annotation(org.springframework.web.bind.annotation.PutMapping)"
        + " || @annotation(org.springframework.web.bind.annotation.PatchMapping)"
        + " || @annotation(org.springframework.web.bind.annotation.DeleteMapping)"
        + " || execution(* cn.zclabs.panova.infrastructure.scaffold.AbstractController.page(..))"
        + " || execution(* cn.zclabs.panova.infrastructure.scaffold.AbstractController.getById(..))"
        + " || execution(* cn.zclabs.panova.infrastructure.scaffold.AbstractController.create(..))"
        + " || execution(* cn.zclabs.panova.infrastructure.scaffold.AbstractController.update(..))"
        + " || execution(* cn.zclabs.panova.infrastructure.scaffold.AbstractController.remove(..))"
        + ")")
    public void mappedControllerMethod() {
    }

    /**
     * 在控制器调用前采集入参，成功返回后采集响应；业务异常原样抛出并保留已采集的请求正文
     * 请求没有接口日志草稿时跳过采集，如过滤器排除的路径和任务执行器协议
     *
     * @param joinPoint 切入点
     * @return {@link Object} 方法结果
     * @throws Throwable 业务异常原样抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Around("mappedControllerMethod()")
    public Object around(ProceedingJoinPoint joinPoint) throws Throwable {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        ApiLogDraft draft = request == null ? null : ApiLogDraft.of(request);
        if (draft == null) {
            return joinPoint.proceed();
        }

        // 1. 先保存请求正文，控制器抛出异常时仍可用于排查
        draft.markEnteredController();
        captureRequestSafely(request, draft, joinPoint);

        // 2. 成功返回后采集响应，Callable 延迟到任务完成时采集
        return captureReturnValue(request, draft, joinPoint.proceed());
    }

    /**
     * 采集组装后的方法入参，采集异常和 StackOverflowError 只记录失败原因
     * 接口声明不存正文时只记跳过原因
     *
     * @param request   当前请求
     * @param draft     接口日志草稿
     * @param joinPoint 切入点
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void captureRequestSafely(HttpServletRequest request, ApiLogDraft draft, ProceedingJoinPoint joinPoint) {
        if (bodyOmitted(draft)) {
            draft.setRequestBody(ApiPayloadCapturer.skipped(Reason.NO_BODY));
            return;
        }
        try {
            Object payload = buildRequestPayload(joinPoint);
            draft.setRequestBody(payload == null
                ? ApiPayloadCapturer.empty()
                : apiPayloadCapturer.captureRequestObject(payload, request.getContentType()));
        } catch (RuntimeException | StackOverflowError ex) {
            log.warn("接口请求正文采集失败，已跳过, uri={}", request.getRequestURI(), ex);
            draft.setRequestBody(ApiPayloadCapturer.skipped(Reason.CAPTURE_FAILED));
        }
    }

    /**
     * 采集控制器返回对象，运行时异常或 StackOverflowError 不替换原返回值
     *
     * @param request 当前请求
     * @param draft   接口日志草稿
     * @param result  返回值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void captureResponseSafely(HttpServletRequest request, ApiLogDraft draft, Object result) {
        try {
            captureCompletedReturn(draft, result);
        } catch (RuntimeException | StackOverflowError ex) {
            log.warn("接口响应正文采集失败，已跳过, uri={}", request.getRequestURI(), ex);
            draft.setResponseBody(ApiPayloadCapturer.skipped(Reason.CAPTURE_FAILED));
        }
    }

    /**
     * 按方法参数名组装业务入参，排除框架辅助参数，上传文件只保留文件名
     * {@link HttpEntity} 只提取正文，解包后不再重新识别文件或辅助参数类型
     *
     * @param joinPoint 切入点
     * @return {@link Object} 待脱敏的请求数据，没有可采集的入参和文件名时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    Object buildRequestPayload(ProceedingJoinPoint joinPoint) {
        Object[] args = joinPoint.getArgs();
        if (ArrayUtils.isEmpty(args)) {
            return null;
        }
        MethodSignature signature = (MethodSignature) joinPoint.getSignature();
        String[] names = signature.getParameterNames();
        Map<String, Object> payload = new LinkedHashMap<>();
        List<String> filenames = new ArrayList<>();

        // 1. 保留原参数下标，避免排除辅助参数后错用业务参数名
        for (int index = 0; index < args.length; index++) {
            Object arg = args[index];
            if (arg == null || collectFilenames(arg, filenames) || isExcludedArg(arg)) {
                continue;
            }
            Object body = arg instanceof HttpEntity<?> entity ? entity.getBody() : arg;
            if (Objects.nonNull(body)) {
                payload.put(parameterName(names, index), body);
            }
        }

        // 2. 文件名统一写入 filenames，沿用覆盖同名业务参数的规则
        if (!filenames.isEmpty()) {
            payload.put(FILENAMES_PARAMETER, filenames);
        }
        return payload.isEmpty() ? null : payload;
    }

    /**
     * 按原下标读取参数名，参数名数组缺失或长度不足时使用 {@code argN}
     * 数组中已有的 {@code null} 名称保持原值
     *
     * @param names 方法参数名，允许 null
     * @param index 原参数下标
     * @return {@link String} 参数名或占位名，对应项为 null 时仍返回 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String parameterName(String[] names, int index) {
        return names != null && index < names.length ? names[index] : "arg%s".formatted(index);
    }

    /**
     * 同步返回值立即采集，{@link Callable} 包装为成功执行后再采集
     * 其他异步类型交给响应分类逻辑标记为跳过，不注册完成回调
     *
     * @param request 当前请求
     * @param draft   接口日志草稿
     * @param result  返回值
     * @return {@link Object} 原返回值或包装后的 {@link Callable}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private Object captureReturnValue(HttpServletRequest request, ApiLogDraft draft, Object result) {
        if (result instanceof Callable<?> callable) {
            return (Callable<Object>) () -> {
                Object inner = callable.call();
                captureResponseSafely(request, draft, inner);
                return inner;
            };
        }
        captureResponseSafely(request, draft, result);
        return result;
    }

    /**
     * 解包返回值并采集响应正文与业务码，异步、二进制和流式正文只记录跳过原因
     *
     * @param draft  接口日志草稿
     * @param result 返回值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private void captureCompletedReturn(ApiLogDraft draft, Object result) {
        // 1. 无返回值时记录空正文
        if (result == null) {
            draft.setResponseBody(ApiPayloadCapturer.empty());
            return;
        }

        // 2. ResponseEntity 只提取正文，空正文仍交给载荷采集器记录
        Object body = result instanceof ResponseEntity<?> entity ? entity.getBody() : result;
        if (isSkippedResponse(body)) {
            // 同时属于异步和二进制类型时，优先记录 async
            draft.setResponseBody(
                ApiPayloadCapturer.skipped(isAsyncResponse(body) ? Reason.ASYNC_RESPONSE : Reason.BINARY_RESPONSE));
            return;
        }

        // 3. 提取统一返回对象的业务码，再按响应类型脱敏；声明不存正文的接口只留业务码
        if (body instanceof R<?> response) {
            draft.setBizCode(String.valueOf(response.code()));
        }
        draft.setResponseBody(bodyOmitted(draft)
            ? ApiPayloadCapturer.skipped(Reason.NO_BODY)
            : apiPayloadCapturer.captureResponseObject(body, responseContentType(result)));
    }

    /**
     * 接口是否用 {@link ApiLog} 声明了不存正文；声明了就不再序列化入参和返回值
     *
     * @param draft 接口日志草稿
     * @return {@code boolean} 声明为 {@link ApiLogMode#NO_BODY} 时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static boolean bodyOmitted(ApiLogDraft draft) {
        return draft.getOperation().logMode() == ApiLogMode.NO_BODY;
    }

    /**
     * 依次读取 {@link ResponseEntity} 和 Servlet 响应的 Content-Type，均未提供时返回 {@code null}
     *
     * @param result 返回值
     * @return {@link String} 响应类型，尚未确定时为 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static String responseContentType(Object result) {
        if (result instanceof ResponseEntity<?> entity) {
            var contentType = entity.getHeaders().getContentType();
            if (contentType != null) {
                return contentType.toString();
            }
        }
        var response = RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
            ? attributes.getResponse()
            : null;
        return response == null ? null : response.getContentType();
    }

    /**
     * 收集单个文件、文件数组，以及首项为文件的 List 中的文件名，不读取文件内容
     *
     * @param arg       参数
     * @param filenames 文件名列表
     * @return {@code boolean} 已按文件处理为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static boolean collectFilenames(Object arg, List<String> filenames) {
        return switch (arg) {
            case MultipartFile file -> {
                filenames.add(file.getOriginalFilename());
                yield true;
            }
            case MultipartFile[] files -> {
                Arrays.stream(files)
                    .filter(Objects::nonNull)
                    .map(MultipartFile::getOriginalFilename)
                    .forEach(filenames::add);
                yield true;
            }
            case List<?> list when !list.isEmpty() && list.getFirst() instanceof MultipartFile -> {
                list.stream()
                    .filter(MultipartFile.class::isInstance)
                    .map(MultipartFile.class::cast)
                    .map(MultipartFile::getOriginalFilename)
                    .forEach(filenames::add);
                yield true;
            }
            case null, default -> false;
        };
    }

    /**
     * 判断参数是否属于不采集的文件或框架辅助类型；文件名由 {@code collectFilenames} 单独处理
     *
     * @param arg 参数
     * @return {@code boolean} 排除为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    static boolean isExcludedArg(Object arg) {
        return Objects.nonNull(arg) && EXCLUDED_ARG_TYPES.stream().anyMatch(type -> type.isInstance(arg));
    }

    /**
     * 判断正文是否为应跳过的异步、二进制或流式响应，{@code null} 留给空正文处理
     *
     * @param value 返回值
     * @return {@code boolean} 跳过为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    static boolean isSkippedResponse(Object value) {
        return Objects.nonNull(value)
            && (SKIPPED_RESPONSE_TYPES.stream().anyMatch(type -> type.isInstance(value)) || isAsyncResponse(value));
    }

    /**
     * 识别尚未包含最终正文的异步返回值；{@link Callable} 由返回值包装逻辑单独处理
     *
     * @param value 返回值
     * @return {@code boolean} 异步为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    static boolean isAsyncResponse(Object value) {
        return Objects.nonNull(value)
            && (ASYNC_RESPONSE_TYPES.stream().anyMatch(type -> type.isInstance(value))
            || value.getClass().getName().startsWith(REACTOR_PUBLISHER_PREFIX));
    }
}
