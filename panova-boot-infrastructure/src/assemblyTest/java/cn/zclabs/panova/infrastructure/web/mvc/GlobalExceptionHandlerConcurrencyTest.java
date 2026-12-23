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

import cn.zclabs.panova.common.core.R;
import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.core.ExceptionDepthComparator;
import org.springframework.dao.CannotAcquireLockException;
import org.springframework.dao.ConcurrencyFailureException;
import org.springframework.dao.OptimisticLockingFailureException;
import org.springframework.dao.PessimisticLockingFailureException;
import org.springframework.dao.TransientDataAccessResourceException;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.TransactionSystemException;
import org.springframework.web.bind.annotation.ExceptionHandler;

import java.lang.reflect.Method;
import java.sql.SQLException;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

/**
 * 并发写入冲突按可重试的业务提示返回，中英文案都存在
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class GlobalExceptionHandlerConcurrencyTest {

    /**
     * 被测异常处理器
     */
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(mock(ExceptionLogRecorder.class),
        mock(ApiPayloadCapturer.class));

    @ParameterizedTest
    @MethodSource("conflicts")
    void concurrencyFailuresGoToTheConflictHandler(ConcurrencyFailureException ex) {
        assertThat(handlerOf(ex)).isEqualTo("handleConcurrencyFailure");
    }

    @Test
    void conflictReturnsConcurrentUpdateInBothLanguages() {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        new I18nUtils(messages);

        ResponseEntity<R<Void>> response = handler.handleConcurrencyFailure(new CannotAcquireLockException("lock"));

        assertThat(response.getStatusCode())
            .isEqualTo(ResultCodeHttpStatusMapper.toHttpStatus(ResultCode.CONCURRENT_UPDATE.getCode()));
        assertThat(response.getBody().code()).isEqualTo(ResultCode.CONCURRENT_UPDATE.getCode());
        String key = ResultCode.CONCURRENT_UPDATE.getMessageKey();
        assertThat(messages.getMessage(key, null, Locale.SIMPLIFIED_CHINESE)).isEqualTo("数据已被修改，请刷新后重试");
        assertThat(messages.getMessage(key, null, Locale.US)).isEqualTo("This data has changed. Refresh and try again");
    }

    @Test
    void otherTransientFailuresStayInternalError() {
        assertThat(handlerOf(new TransientDataAccessResourceException("io"))).isEqualTo("handleException");
    }

    @ParameterizedTest
    @MethodSource("commitConcurrencySqlStates")
    void commitStageTransactionSystemExceptionWithConcurrencySqlStateReturnsConcurrentUpdate(String sqlState)
        throws Exception {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        new I18nUtils(messages);

        TransactionSystemException ex = new TransactionSystemException("commit failed",
            new SQLException("serialization conflict", sqlState));
        assertThat(handlerOf(ex)).isEqualTo("handleTransactionSystemException");

        ResponseEntity<R<Void>> response = handler.handleTransactionSystemException(ex);
        assertThat(response.getStatusCode())
            .isEqualTo(ResultCodeHttpStatusMapper.toHttpStatus(ResultCode.CONCURRENT_UPDATE.getCode()));
        assertThat(response.getBody().code()).isEqualTo(ResultCode.CONCURRENT_UPDATE.getCode());
    }

    @Test
    void commitStageTransactionSystemExceptionWithoutConcurrencyCauseReturnsInternalError() throws Exception {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding("UTF-8");
        messages.setFallbackToSystemLocale(false);
        new I18nUtils(messages);

        TransactionSystemException ex = new TransactionSystemException("commit failed",
            new SQLException("connection reset", "08006"));
        ResponseEntity<R<Void>> response = handler.handleTransactionSystemException(ex);
        assertThat(response.getBody().code()).isEqualTo(ResultCode.INTERNAL_ERROR.getCode());
    }

    static Stream<String> commitConcurrencySqlStates() {
        return Stream.of("40001", "40P01", "55P03");
    }

    /**
     * 按 Spring 的规则找出处理该异常的方法：声明的异常类型中继承层级最近的一个
     *
     * @param ex 异常
     * @return {@link String} 处理方法名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static String handlerOf(Exception ex) {
        Map<Class<? extends Throwable>, String> handlers = new HashMap<>();
        for (Method method : GlobalExceptionHandler.class.getMethods()) {
            ExceptionHandler annotation = method.getAnnotation(ExceptionHandler.class);
            if (annotation != null) {
                Arrays.stream(annotation.value()).filter(type -> type.isInstance(ex))
                    .forEach(type -> handlers.put(type, method.getName()));
            }
        }
        return handlers.get(ExceptionDepthComparator.findClosestMatch(handlers.keySet(), ex));
    }

    /**
     * 等锁超时、悲观锁、乐观锁三类冲突
     *
     * @return {@link Stream} 异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    static Stream<ConcurrencyFailureException> conflicts() {
        return Stream.of(new CannotAcquireLockException("lock timeout"),
            new PessimisticLockingFailureException("deadlock"),
            new OptimisticLockingFailureException("stale"));
    }
}
