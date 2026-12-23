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

package cn.zclabs.panova.infrastructure.security.satoken;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.SaTokenException;
import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.web.mvc.ResultCodeHttpStatusMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Sa-Token 异常处理器
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-03-01
 */
@Slf4j
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
@RequiredArgsConstructor
public class SaTokenExceptionHandler {

    private final ExceptionLogRecorder exceptionLogRecorder;

    /**
     * 处理 Sa-Token 认证鉴权异常
     *
     * @param ex Sa-Token 异常
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    @ExceptionHandler(SaTokenException.class)
    public ResponseEntity<R<Void>> handleSaTokenException(SaTokenException ex) {
        exceptionLogRecorder.record(ex);
        if (ex instanceof NotLoginException notLoginException) {
            ResultCode resultCode = resultCodeOf(notLoginException);
            log.debug("未登录或登录已失效: type={}", notLoginException.getType());
            return fail(resultCode);
        }
        log.warn("鉴权请求被拒绝: exceptionType={}", ex.getClass().getSimpleName());
        return fail(ResultCode.API_PERMISSION_DENIED);
    }

    /**
     * 按结果码映射 HTTP 状态，并返回当前语言的默认提示
     *
     * @param resultCode 业务结果码
     * @return {@link ResponseEntity} 统一错误响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static ResponseEntity<R<Void>> fail(ResultCode resultCode) {
        return ResponseEntity.status(ResultCodeHttpStatusMapper.toHttpStatus(resultCode))
            .body(R.fail(resultCode, I18nUtils.getMessage(resultCode.getMessageKey())));
    }

    /**
     * 将 Sa-Token 未登录异常映射为业务结果码
     *
     * @param exception Sa-Token 未登录异常
     * @return {@link ResultCode} 业务结果码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-03-01
     */
    private static ResultCode resultCodeOf(NotLoginException exception) {
        return switch (exception.getType()) {
            case NotLoginException.NOT_TOKEN -> ResultCode.SESSION_NOT_FOUND;
            case NotLoginException.TOKEN_TIMEOUT, NotLoginException.TOKEN_FREEZE -> ResultCode.ACCESS_TOKEN_EXPIRED;
            case NotLoginException.INVALID_TOKEN -> ResultCode.ACCESS_TOKEN_INVALID;
            case NotLoginException.NO_PREFIX -> ResultCode.ACCESS_TOKEN_FORMAT_INVALID;
            case NotLoginException.KICK_OUT -> ResultCode.SESSION_KICKED;
            case NotLoginException.BE_REPLACED -> ResultCode.SESSION_REPLACED;
            default -> ResultCode.UNAUTHORIZED;
        };
    }
}
