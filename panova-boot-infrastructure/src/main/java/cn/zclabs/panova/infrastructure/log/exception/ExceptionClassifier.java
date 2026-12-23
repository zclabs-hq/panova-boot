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

package cn.zclabs.panova.infrastructure.log.exception;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import cn.dev33.satoken.exception.NotRoleException;
import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.util.HashUtils;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import lombok.Builder;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.exception.ExceptionUtils;
import org.springframework.dao.DataAccessException;

import java.net.ConnectException;
import java.net.SocketTimeoutException;
import java.net.UnknownHostException;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.TimeoutException;
import java.util.stream.Collectors;

/**
 * 异常分类与问题指纹：判断异常类型，用业务栈帧算出聚合指纹，并给出异常发生位置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
final class ExceptionClassifier {

    /**
     * 可归为参数校验失败的异常类名
     */
    private static final Set<String> VALIDATION_CLASS_NAMES = Set.of(
        "org.springframework.web.bind.MethodArgumentNotValidException",
        "org.springframework.validation.BindException",
        "jakarta.validation.ConstraintViolationException",
        "org.springframework.http.converter.HttpMessageNotReadableException",
        "org.springframework.web.bind.MissingServletRequestParameterException",
        "org.springframework.web.method.annotation.MethodArgumentTypeMismatchException");

    /**
     * 识别 Spring HTTP 客户端异常的包名前缀
     */
    private static final String WEB_CLIENT_PREFIX = "org.springframework.web.client.";

    /**
     * 识别应用自身栈帧的包名前缀
     */
    private static final String APPLICATION_PACKAGE = "cn.zclabs.panova.";

    /**
     * 业务模块的包名前缀，其后一段是模块名
     */
    private static final String MODULE_PACKAGE = "cn.zclabs.panova.modules.";

    /**
     * 栈帧都不在业务模块中时使用的模块名
     */
    private static final String DEFAULT_MODULE = "infrastructure";

    /**
     * 参与指纹计算的业务栈帧数量
     */
    private static final int FINGERPRINT_FRAME_LIMIT = 5;

    private ExceptionClassifier() {
    }

    /**
     * 分类结果
     *
     * @param type             异常类型
     * @param errorCode        业务错误码，非业务异常为空
     * @param exceptionClass   异常类全名
     * @param rootClass        根因类全名，与异常类相同时为空
     * @param fingerprint      指纹，SHA-256 小写十六进制
     * @param fingerprintInput 指纹原文
     * @param location         首个业务栈帧，没有时取异常类全名
     * @param module           业务栈帧中首个业务模块的模块名，如 sales，没有时为 infrastructure
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    @Builder
    record Classification(
        LogExceptionType type,
        String errorCode,
        String exceptionClass,
        String rootClass,
        String fingerprint,
        String fingerprintInput,
        String location,
        String module) {
    }

    /**
     * 计算异常类型、根因、位置、模块和指纹，忽略异常类自身的栈帧
     * 指纹使用异常类、根因类和业务栈帧，不含消息；依赖故障另含对端信息
     *
     * @param ex   异常
     * @param peer 对端，可空
     * @return {@link Classification} 分类结果
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static Classification classify(Throwable ex, String peer) {
        // 1. 确定类型、业务错误码和根因，根因与异常本身相同时不重复记录
        LogExceptionType type = typeOf(ex);
        String errorCode = ex instanceof BizException bizException ? String.valueOf(bizException.getCode()) : null;
        String exceptionClass = ex.getClass().getName();
        String rootClass = ExceptionUtils.getRootCause(ex).getClass().getName();
        if (rootClass.equals(exceptionClass)) {
            rootClass = null;
        }

        // 2. 取业务栈帧并跳过异常类自身的帧，否则业务异常的位置都会落在工厂方法上；首帧作为位置，前几帧参与指纹
        List<StackTraceElement> frames = Arrays.stream(ex.getStackTrace())
            .filter(frame -> frame.getClassName().startsWith(APPLICATION_PACKAGE))
            .filter(frame -> !frame.getClassName().equals(exceptionClass))
            .limit(FINGERPRINT_FRAME_LIMIT)
            .toList();
        String location = frames.isEmpty() ? exceptionClass
            : "%s:%d".formatted(formatMethod(frames.getFirst()), frames.getFirst().getLineNumber());

        // 3. 拼接指纹原文，只有依赖故障带上对端
        String fingerprintInput = "%s|%s|%s".formatted(exceptionClass, StringUtils.defaultString(rootClass),
            frames.stream().map(ExceptionClassifier::formatMethod).collect(Collectors.joining(Chars.COMMA)));
        if (type == LogExceptionType.DEPENDENCY) {
            fingerprintInput = "%s|%s".formatted(fingerprintInput, StringUtils.defaultString(peer));
        }
        return Classification.builder()
            .type(type)
            .errorCode(errorCode)
            .exceptionClass(exceptionClass)
            .rootClass(rootClass)
            .fingerprint(HashUtils.sha256Hex(fingerprintInput))
            .fingerprintInput(fingerprintInput)
            .location(location)
            .module(moduleOf(frames))
            .build();
    }

    /**
     * 取栈帧中首个业务模块的模块名，即 {@code cn.zclabs.panova.modules.} 之后的一段
     *
     * @param frames 业务栈帧
     * @return {@link String} 模块名，栈帧都不在业务模块中时为 infrastructure
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static String moduleOf(List<StackTraceElement> frames) {
        for (StackTraceElement frame : frames) {
            String className = frame.getClassName();
            int end = className.indexOf('.', MODULE_PACKAGE.length());
            if (className.startsWith(MODULE_PACKAGE) && end > MODULE_PACKAGE.length()) {
                return className.substring(MODULE_PACKAGE.length(), end);
            }
        }
        return DEFAULT_MODULE;
    }

    /**
     * 按传入异常识别认证、权限、业务和参数错误，依赖故障会沿 cause 继续检查
     * 代码缺陷只看传入异常本身，不按嵌套异常判断
     *
     * @param ex 异常
     * @return {@link LogExceptionType} 类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static LogExceptionType typeOf(Throwable ex) {
        // 1. 先识别认证、授权和业务主动拒绝
        if (ex instanceof NotLoginException) {
            return LogExceptionType.AUTHENTICATION;
        }
        if (ex instanceof NotPermissionException || ex instanceof NotRoleException) {
            return LogExceptionType.AUTHORIZATION;
        }
        if (ex instanceof BizException bizException) {
            if (ResultCode.isUnauthorizedCode(bizException.getCode())) {
                return LogExceptionType.AUTHENTICATION;
            }
            if (ResultCode.isForbiddenCode(bizException.getCode())) {
                return LogExceptionType.AUTHORIZATION;
            }
            return LogExceptionType.BUSINESS;
        }

        // 2. 再依次判断参数校验、外部依赖和代码缺陷，都不匹配时归为未知异常
        if (isValidation(ex)) {
            return LogExceptionType.VALIDATION;
        }
        if (isDependency(ex)) {
            return LogExceptionType.DEPENDENCY;
        }
        if (isBug(ex)) {
            return LogExceptionType.BUG;
        }
        return LogExceptionType.UNEXPECTED;
    }

    /**
     * 是否参数校验失败，沿继承链匹配，自定义子类也能识别
     *
     * @param ex 异常
     * @return {@code boolean} 校验类为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static boolean isValidation(Throwable ex) {
        for (Class<?> type = ex.getClass(); type != null && type != Object.class; type = type.getSuperclass()) {
            if (VALIDATION_CLASS_NAMES.contains(type.getName())) {
                return true;
            }
        }
        return false;
    }

    /**
     * 原因链上是否有依赖故障
     *
     * @param ex 异常
     * @return {@code boolean} 依赖故障为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static boolean isDependency(Throwable ex) {
        Throwable current = ex;
        while (current != null) {
            // RedisConnectionFailureException 继承自 DataAccessException，此处一并涵盖
            if (current instanceof DataAccessException
                || current instanceof SQLException
                || current instanceof ConnectException
                || current instanceof SocketTimeoutException
                || current instanceof UnknownHostException
                || current instanceof TimeoutException
                || current.getClass().getName().startsWith(WEB_CLIENT_PREFIX)) {
                return true;
            }
            current = current.getCause();
        }
        return false;
    }

    /**
     * 传入异常本身是否属于常见的代码缺陷类型，不看原因链
     *
     * @param ex 异常
     * @return {@code boolean} 缺陷为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static boolean isBug(Throwable ex) {
        return ex instanceof NullPointerException
            || ex instanceof ClassCastException
            || ex instanceof IllegalStateException
            || ex instanceof IndexOutOfBoundsException
            || ex instanceof UnsupportedOperationException
            || ex instanceof ArithmeticException
            || ex instanceof IllegalArgumentException;
    }


    /**
     * 用类简名加方法名表示栈帧，内部类保留 {@code $} 后缀
     *
     * @param frame 栈帧
     * @return {@link String} 类简名与方法名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static String formatMethod(StackTraceElement frame) {
        String className = frame.getClassName();
        return "%s.%s".formatted(className.substring(className.lastIndexOf('.') + 1), frame.getMethodName());
    }
}
