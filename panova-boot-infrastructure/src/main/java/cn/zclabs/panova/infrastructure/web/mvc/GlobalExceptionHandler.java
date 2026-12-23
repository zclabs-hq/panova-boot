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

package cn.zclabs.panova.infrastructure.web.mvc;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.web.FileRangeException;
import cn.zclabs.panova.infrastructure.web.HttpRequestUtils;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.ConstraintViolationException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.context.support.DefaultMessageSourceResolvable;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.validation.BindException;
import org.springframework.validation.BindingResult;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.servlet.NoHandlerFoundException;
import org.springframework.web.servlet.resource.NoResourceFoundException;
import org.springframework.web.util.DisconnectedClientHelper;

import java.sql.SQLException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * 处理 MVC 请求中的业务、绑定和框架异常，生成对应 HTTP 状态与错误响应
 * 常规错误使用统一正文，文件范围错误按 416 返回空响应；过滤器链中的异常不由本类直接拦截
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
@Slf4j
@RestControllerAdvice
@RequiredArgsConstructor
public class GlobalExceptionHandler {

    /**
     * 串行化失败、死锁、锁等待超时对应的 PostgreSQL SQLSTATE
     */
    private static final Set<String> CONCURRENCY_SQL_STATES = Set.of("40001", "40P01", "55P03");

    private final ExceptionLogRecorder exceptionLogRecorder;

    private final ApiPayloadCapturer apiPayloadCapturer;

    /**
     * multipart 在进入用例前拒绝超大上传时，返回可处理的业务提示
     *
     * @param ex 容器检测到的大小限制异常
     * @return {@link ResponseEntity} HTTP 413 与统一错误正文
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<R<Void>> handleFileSizeLimit(MaxUploadSizeExceededException ex) {
        exceptionLogRecorder.record(ex);
        return ResponseEntity.status(ex.getStatusCode())
            .body(R.fail(ResultCode.BAD_REQUEST, I18nUtils.getMessage("file.size.invalid")));
    }

    /**
     * 原件范围错误按 HTTP 416 返回，不将可恢复的 Range 请求当作服务器异常
     *
     * @param ex 包含实际原件长度的范围错误
     * @return {@link ResponseEntity} 带原件长度的空响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(FileRangeException.class)
    public ResponseEntity<Void> handleFileRange(FileRangeException ex) {
        return ResponseEntity.status(HttpStatus.REQUESTED_RANGE_NOT_SATISFIABLE)
            .header(HttpHeaders.CONTENT_RANGE, "bytes */%d".formatted(ex.getSize()))
            .header(HttpHeaders.CACHE_CONTROL, "no-store").build();
    }

    /**
     * 从 BindingResult 中提取第一个字段校验错误消息，没有字段错误时使用通用校验提示
     *
     * @param bindingResult 绑定结果
     * @return {@link String} 错误消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static String extractFieldErrorMessage(BindingResult bindingResult) {
        return Optional.ofNullable(bindingResult.getFieldError())
            .map(DefaultMessageSourceResolvable::getDefaultMessage)
            .orElseGet(() -> I18nUtils.getMessage("common.param-invalid"));
    }

    /**
     * 处理业务异常
     *
     * @param ex 业务异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(BizException.class)
    public ResponseEntity<R<Void>> handleBizException(BizException ex) {
        int code = ex.getCode();
        // 高频限流由访问日志记录响应状态，避免为每次拒绝写入异常记录
        if (code != ResultCode.RATE_LIMIT_EXCEEDED.getCode()) {
            exceptionLogRecorder.record(ex);
            log.error("业务请求失败: code={}, message={}, userId={}, tenantId={}, contextType={}",
                code, I18nUtils.getMessage(ex, I18nUtils.LOG_LOCALE), UserContextHolder.userId(),
                UserContextHolder.tenantId(), UserContextHolder.workspaceType(), ex);
        }
        HttpStatus status = ResultCodeHttpStatusMapper.toHttpStatus(code);
        String message = I18nUtils.getMessage(ex);
        return ResponseEntity.status(status).body(R.fail(code, message));
    }

    /**
     * 并发写入冲突按可重试的业务提示返回，不当作服务器异常
     * <p>
     * 包括等锁超时、死锁、串行化冲突和 Spring 的乐观锁异常；MyBatis-Plus 乐观锁不匹配时只返回 0 行，
     * 由调用方按同一错误码处理
     *
     * @param ex Spring 翻译后的并发冲突异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(ConcurrencyFailureException.class)
    public ResponseEntity<R<Void>> handleConcurrencyFailure(ConcurrencyFailureException ex) {
        return handleBizException(BizException.i18n(ResultCode.CONCURRENT_UPDATE,
            ResultCode.CONCURRENT_UPDATE.getMessageKey(), ex));
    }

    /**
     * 事务提交阶段触发的串行化冲突、死锁或锁超时按并发更新冲突处理，其余事务系统异常交由通用异常处理
     *
     * @param ex 事务提交或回滚阶段异常
     * @return {@link ResponseEntity} 统一错误响应
     * @throws Exception 非并发冲突且客户端已断开时原样抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    @ExceptionHandler(TransactionSystemException.class)
    public ResponseEntity<R<Void>> handleTransactionSystemException(TransactionSystemException ex) throws Exception {
        if (isConcurrencyException(ex)) {
            return handleBizException(BizException.i18n(ResultCode.CONCURRENT_UPDATE,
                ResultCode.CONCURRENT_UPDATE.getMessageKey(), ex));
        }
        return handleException(ex);
    }

    /**
     * 判断异常链中是否包含 Spring 并发冲突异常或数据库串行化/死锁/锁超时 SQLSTATE
     *
     * @param ex 待检查的异常
     * @return {@code boolean} 属于并发写入冲突返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    private static boolean isConcurrencyException(Throwable ex) {
        return ExceptionUtils.getThrowableList(ex).stream().anyMatch(cause ->
            cause instanceof ConcurrencyFailureException
                || (cause instanceof SQLException sqlEx
                && sqlEx.getSQLState() != null
                && CONCURRENCY_SQL_STATES.contains(sqlEx.getSQLState())));
    }

    /**
     * 处理 @RequestBody 参数校验异常
     *
     * @param ex 参数校验异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(MethodArgumentNotValidException.class)
    public ResponseEntity<R<Void>> handleMethodArgumentNotValidException(MethodArgumentNotValidException ex) {
        exceptionLogRecorder.record(ex);
        return failBinding(ex.getBindingResult());
    }

    /**
     * 处理表单参数绑定异常
     *
     * @param ex 绑定异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(BindException.class)
    public ResponseEntity<R<Void>> handleBindException(BindException ex) {
        exceptionLogRecorder.record(ex);
        return failBinding(ex.getBindingResult());
    }

    /**
     * 返回首个字段校验错误，没有字段错误时使用默认提示
     * 同时保存被拒字段的脱敏采集结果，供接口日志使用
     *
     * @param bindingResult 绑定结果
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private ResponseEntity<R<Void>> failBinding(BindingResult bindingResult) {
        String message = extractFieldErrorMessage(bindingResult);
        R<Void> body = R.fail(ResultCode.BAD_REQUEST, message);
        captureBindingFailure(bindingResult, body);
        return ResponseEntity.badRequest().body(body);
    }

    /**
     * 为未进入 Controller 切面的校验失败向接口日志草稿补充采集结果和业务码
     * 请求采集只包含被拒字段值，不还原完整 HTTP 请求体；请求没有草稿时跳过
     *
     * @param bindingResult 绑定结果
     * @param body          即将返回的统一响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private void captureBindingFailure(BindingResult bindingResult, R<Void> body) {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        ApiLogDraft draft = request == null ? null : ApiLogDraft.of(request);
        if (draft == null) {
            return;
        }
        Map<String, Object> rejected = bindingResult.getFieldErrors().stream()
            .collect(LinkedHashMap::new, (map, fieldError) ->
                map.put(fieldError.getField(), fieldError.getRejectedValue()), Map::putAll);
        draft.setRequestBody(apiPayloadCapturer.captureRequestObject(rejected, request.getContentType()));
        draft.setResponseBody(apiPayloadCapturer.captureResponseObject(body, "application/json"));
        draft.setBizCode(String.valueOf(body.code()));
    }

    /**
     * 处理路径参数、请求参数等约束校验异常
     *
     * @param ex 约束违反异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(ConstraintViolationException.class)
    public ResponseEntity<R<Void>> handleConstraintViolationException(ConstraintViolationException ex) {
        exceptionLogRecorder.record(ex);
        return ResponseEntity.badRequest()
            .body(R.fail(ResultCode.BAD_REQUEST, I18nUtils.getMessage("common.param-invalid")));
    }

    /**
     * 处理缺少请求参数异常
     *
     * @param ex 缺少参数异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(MissingServletRequestParameterException.class)
    public ResponseEntity<R<Void>> handleMissingServletRequestParameterException(
        MissingServletRequestParameterException ex) {
        exceptionLogRecorder.record(ex);
        return ResponseEntity.badRequest()
            .body(R.fail(ResultCode.BAD_REQUEST, I18nUtils.getMessage("common.param-invalid")));
    }

    /**
     * 处理请求参数类型不匹配异常
     *
     * @param ex 类型不匹配异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(MethodArgumentTypeMismatchException.class)
    public ResponseEntity<R<Void>> handleMethodArgumentTypeMismatchException(MethodArgumentTypeMismatchException ex) {
        exceptionLogRecorder.record(ex);
        return ResponseEntity.badRequest()
            .body(R.fail(ResultCode.BAD_REQUEST, I18nUtils.getMessage("common.bad-request")));
    }

    /**
     * 处理请求体 JSON 不可读异常
     *
     * @param ex 请求体解析异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(HttpMessageNotReadableException.class)
    public ResponseEntity<R<Void>> handleHttpMessageNotReadableException(HttpMessageNotReadableException ex) {
        exceptionLogRecorder.record(ex);
        return ResponseEntity.badRequest()
            .body(R.fail(ResultCode.BAD_REQUEST, I18nUtils.getMessage("common.json.invalid-format")));
    }

    /**
     * 请求方法不匹配时保留 Spring 根据路由生成的 Allow 响应头，不记入异常日志
     *
     * @param ex 请求方法不受支持的异常
     * @return {@link ResponseEntity} HTTP 405 响应及统一格式的错误信息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @ExceptionHandler(HttpRequestMethodNotSupportedException.class)
    public ResponseEntity<R<Void>> handleMethodNotAllowed(HttpRequestMethodNotSupportedException ex) {
        return ResponseEntity.status(ex.getStatusCode()).headers(ex.getHeaders())
            .body(R.fail(ResultCode.BAD_REQUEST, I18nUtils.getMessage("common.method-not-allowed")));
    }

    /**
     * 请求没有匹配到接口或静态资源时返回 404，不记入异常日志
     *
     * @param ex 未匹配到处理入口的异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler({NoResourceFoundException.class, NoHandlerFoundException.class})
    public ResponseEntity<R<Void>> handleMissingResource(Exception ex) {
        log.warn("请求没有匹配到接口: path={}, exception={}", currentRequestPath(), ex.getClass().getSimpleName());
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
            .body(R.fail(ResultCode.NOT_FOUND, I18nUtils.getMessage(ResultCode.NOT_FOUND.getMessageKey())));
    }

    /**
     * 读取当前请求路径，没有请求上下文时返回空串
     *
     * @return {@link String} 请求路径
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static String currentRequestPath() {
        HttpServletRequest request = HttpRequestUtils.currentRequest();
        return request == null ? Chars.EMPTY : request.getRequestURI();
    }

    /**
     * 处理未单独声明的异常，原因链中的业务异常按业务提示响应，其余返回 500 并告警
     * 客户端断连异常原样抛给 Spring，不记录异常或继续写响应
     *
     * @param ex 未捕获异常
     * @return {@link ResponseEntity} 统一错误响应
     * @throws Exception 客户端断开类异常，原样抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    @ExceptionHandler(Exception.class)
    public ResponseEntity<R<Void>> handleException(Exception ex) throws Exception {
        // 刷新、关闭页面或取消下载后，SSE 心跳和文件写入都会失败，这不是服务端异常
        if (DisconnectedClientHelper.isClientDisconnectedException(ex)) {
            throw ex;
        }
        BizException wrapped = ExceptionUtils.throwableOfType(ex, BizException.class);
        if (wrapped != null) {
            return handleBizException(wrapped);
        }
        if (isConcurrencyException(ex)) {
            return handleBizException(BizException.i18n(ResultCode.CONCURRENT_UPDATE,
                ResultCode.CONCURRENT_UPDATE.getMessageKey(), ex));
        }
        exceptionLogRecorder.recordUnhandled(ex);
        log.error("未处理的请求异常: userId={}, tenantId={}, contextType={}",
            UserContextHolder.userId(), UserContextHolder.tenantId(), UserContextHolder.workspaceType(), ex);
        return ResponseEntity.status(ResultCodeHttpStatusMapper.toHttpStatus(ResultCode.INTERNAL_ERROR))
            .body(R.fail(ResultCode.INTERNAL_ERROR, I18nUtils.getMessage(ResultCode.INTERNAL_ERROR.getMessageKey())));
    }
}
