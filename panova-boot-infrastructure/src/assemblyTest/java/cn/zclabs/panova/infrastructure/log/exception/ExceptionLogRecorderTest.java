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

import cn.zclabs.panova.common.enums.ResultCode;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarm;
import cn.zclabs.panova.infrastructure.alarm.UnhandledExceptionAlarmHook;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.LogDispatcher;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import cn.zclabs.panova.plugins.log.storage.api.dto.ExceptionLogEventDTO;
import cn.zclabs.panova.plugins.log.storage.api.enums.LogExceptionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.context.MessageSource;
import org.springframework.context.NoSuchMessageException;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.context.support.ResourceBundleMessageSource;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BindException;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * 异常日志入口：默认采集 BUSINESS / VALIDATION，未处理的 500 异常另外交给告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class ExceptionLogRecorderTest {

    /**
     * 日志缓冲
     */
    private final LogDispatcher logDispatcher = mock(LogDispatcher.class);

    /**
     * 告警回调
     */
    private final UnhandledExceptionAlarmHook alarmHook = mock(UnhandledExceptionAlarmHook.class);

    @AfterEach
    void clearRequest() {
        RequestContextHolder.resetRequestAttributes();
        LocaleContextHolder.resetLocaleContext();
    }

    @Test
    void recordsBusinessAndValidationByDefault() {
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.record(BizException.of(ResultCode.BAD_REQUEST));
        recorder.record(new BindException(new Object(), "target"));

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher, times(2)).dispatchException(captor.capture());
        assertEquals(LogExceptionType.BUSINESS, captor.getAllValues().getFirst().exceptionType());
        assertEquals(LogExceptionType.VALIDATION, captor.getAllValues().get(1).exceptionType());
        verifyNoInteractions(alarmHook);
    }

    @Test
    void businessMessageTranslatesToLogLocaleAndStoresKeyAndArguments() {
        LocaleContextHolder.setLocale(Locale.US);
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.record(BizException.i18n("table.filter.sort.max", 50));

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher).dispatchException(captor.capture());
        ExceptionLogEventDTO event = captor.getValue();
        assertEquals("排序最多支持 50 个字段", event.message());
        assertEquals("table.filter.sort.max", event.context().get("message_key"));
        assertEquals(List.of("50"), event.context().get("message_args"));
        assertEquals("infrastructure", event.module());
        assertTrue(String.valueOf(event.context().get("location"))
            .startsWith("ExceptionLogRecorderTest.businessMessageTranslatesToLogLocaleAndStoresKeyAndArguments:"));
    }

    @Test
    void resultCodeBusinessExceptionUsesDefaultKeyWithoutEmptyArgs() {
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.record(BizException.of(ResultCode.NO_TENANT_ACCESS));

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher).dispatchException(captor.capture());
        ExceptionLogEventDTO event = captor.getValue();
        assertEquals("暂无可进入的租户工作区，请联系管理员开通后再登录", event.message());
        assertEquals("auth.login.tenant.unavailable", event.context().get("message_key"));
        assertFalse(event.context().containsKey("message_args"));
    }

    @Test
    void missingI18nKeyFallsBackToOriginalKeyAndArgs() {
        MessageSource missingSource = mock(MessageSource.class);
        when(missingSource.getMessage(eq("table.filter.sort.max"), any(), eq(I18nUtils.LOG_LOCALE)))
            .thenThrow(new NoSuchMessageException("table.filter.sort.max"));
        ExceptionLogRecorder recorder = recorder(new LogProperties(), missingSource);

        recorder.record(BizException.i18n("table.filter.sort.max", 50));

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher).dispatchException(captor.capture());
        ExceptionLogEventDTO event = captor.getValue();
        assertEquals("table.filter.sort.max [50]", event.message());
        assertEquals("table.filter.sort.max", event.context().get("message_key"));
        assertEquals(List.of("50"), event.context().get("message_args"));
    }

    @Test
    void invalidI18nPatternFallsBackWithoutBreakingRecord() {
        MessageSource brokenSource = mock(MessageSource.class);
        when(brokenSource.getMessage(eq("table.filter.sort.max"), any(), eq(I18nUtils.LOG_LOCALE)))
            .thenThrow(new IllegalArgumentException("unmatched braces"));
        ExceptionLogRecorder recorder = recorder(new LogProperties(), brokenSource);

        recorder.record(BizException.i18n("table.filter.sort.max", 50));

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher).dispatchException(captor.capture());
        ExceptionLogEventDTO event = captor.getValue();
        assertEquals("table.filter.sort.max [50]", event.message());
        assertEquals("table.filter.sort.max", event.context().get("message_key"));
    }

    @Test
    void businessMessageRedactsSensitiveArgAndPreservesNullArg() {
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.record(BizException.i18n("table.filter.sort.max", "token=abc-secret"));
        recorder.record(BizException.i18n("table.filter.sort.max", new Object[]{null}));

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher, times(2)).dispatchException(captor.capture());
        ExceptionLogEventDTO first = captor.getAllValues().getFirst();
        ExceptionLogEventDTO second = captor.getAllValues().get(1);
        assertEquals("排序最多支持 token=*** 个字段", first.message());
        assertFalse(first.message().contains("abc-secret"));
        assertEquals(List.of("token=***"), first.context().get("message_args"));
        assertEquals("排序最多支持 null 个字段", second.message());
        assertEquals(Collections.singletonList(null), second.context().get("message_args"));
    }

    @Test
    void blankExceptionMessageFallsBackToClassNameAndLocation() {
        ExceptionLogRecorder recorder = recorder(new LogProperties());
        IllegalStateException externalBlank = new IllegalStateException("   ");
        externalBlank.setStackTrace(new StackTraceElement[]{
            new StackTraceElement("org.springframework.Service", "invoke", "Service.java", 1)
        });

        recorder.recordUnhandled(new NullPointerException());
        recorder.record(externalBlank);

        ArgumentCaptor<ExceptionLogEventDTO> captor = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher, times(2)).dispatchException(captor.capture());
        ExceptionLogEventDTO npeEvent = captor.getAllValues().getFirst();
        ExceptionLogEventDTO externalEvent = captor.getAllValues().get(1);
        assertTrue(npeEvent.message().startsWith(
            "NullPointerException (ExceptionLogRecorderTest.blankExceptionMessageFallsBackToClassNameAndLocation:"));
        assertTrue(npeEvent.message().endsWith(")"));
        ArgumentCaptor<UnhandledExceptionAlarm> alarmCaptor = ArgumentCaptor.forClass(UnhandledExceptionAlarm.class);
        verify(alarmHook).alarm(alarmCaptor.capture());
        assertEquals(npeEvent.message(), alarmCaptor.getValue().message());
        assertEquals("IllegalStateException", externalEvent.message());
    }

    @Test
    void recordDoesNotAlarmEvenForServerErrors() {
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.record(new IllegalStateException("boom"));
        recorder.recordOutbound(new IllegalStateException("boom"), "api.example.com");

        verify(logDispatcher, times(2)).dispatchException(any());
        verifyNoInteractions(alarmHook);
    }

    @Test
    void recordUnhandledLogsAndAlarms() {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/sales/order/create");
        request.setQueryString("token=secret");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.recordUnhandled(new IllegalStateException("password=abc123 broken"));

        ArgumentCaptor<ExceptionLogEventDTO> logged = ArgumentCaptor.forClass(ExceptionLogEventDTO.class);
        verify(logDispatcher).dispatchException(logged.capture());
        ArgumentCaptor<UnhandledExceptionAlarm> captor = ArgumentCaptor.forClass(UnhandledExceptionAlarm.class);
        verify(alarmHook).alarm(captor.capture());
        UnhandledExceptionAlarm alarm = captor.getValue();
        assertEquals(logged.getValue().fingerprint(), alarm.fingerprint());
        assertEquals(IllegalStateException.class.getName(), alarm.exceptionClass());
        assertEquals(logged.getValue().message(), alarm.message());
        assertFalse(alarm.message().contains("abc123"));
        assertEquals("POST /sales/order/create", alarm.requestPath());
        assertNotNull(alarm.occurredAt());
    }

    @Test
    void recordUnhandledAlarmsWhenTypeIsNotCaptured() {
        LogProperties properties = new LogProperties();
        properties.getCapture().getException().setIncludeTypes(EnumSet.of(LogExceptionType.BUSINESS));
        ExceptionLogRecorder recorder = recorder(properties);

        recorder.recordUnhandled(new IllegalStateException("boom"));

        verify(logDispatcher, never()).dispatchException(any());
        verify(alarmHook).alarm(any());
    }

    @Test
    void alarmFailureDoesNotStopExceptionLog() {
        doThrow(new IllegalStateException("executor rejected")).when(alarmHook).alarm(any());
        ExceptionLogRecorder recorder = recorder(new LogProperties());

        recorder.recordUnhandled(new IllegalStateException("boom"));

        verify(logDispatcher).dispatchException(any());
    }

    /**
     * 创建带告警回调和真实消息资源的记录器
     *
     * @param properties 日志配置
     * @return {@link ExceptionLogRecorder} 记录器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    private ExceptionLogRecorder recorder(LogProperties properties) {
        ResourceBundleMessageSource messages = new ResourceBundleMessageSource();
        messages.setBasenames(cn.zclabs.panova.infrastructure.i18n.TestMessageBundles.basenames());
        messages.setDefaultEncoding(StandardCharsets.UTF_8.name());
        messages.setFallbackToSystemLocale(false);
        return recorder(properties, messages);
    }

    /**
     * 创建带告警回调和指定消息源的记录器
     *
     * @param properties    日志配置
     * @param messageSource 国际化消息源
     * @return {@link ExceptionLogRecorder} 记录器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-05
     */
    @SuppressWarnings("unchecked")
    private ExceptionLogRecorder recorder(LogProperties properties, MessageSource messageSource) {
        ObjectProvider<UnhandledExceptionAlarmHook> hookProvider = mock(ObjectProvider.class);
        when(hookProvider.getIfAvailable()).thenReturn(alarmHook);
        return new ExceptionLogRecorder(logDispatcher, properties, hookProvider, messageSource);
    }
}
