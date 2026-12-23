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
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.infrastructure.i18n.I18nTestSupport;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.modules.system.application.service.SysPlatformUserService;
import cn.zclabs.panova.modules.system.controller.SysPlatformUserController;
import org.apache.catalina.connector.ClientAbortException;
import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mybatis.spring.MyBatisSystemException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.context.request.async.AsyncRequestNotUsableException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * 只有未处理的服务端异常触发告警，业务提示、参数错误、404 和 405 不告警
 * 客户端断开时原样抛出异常，不记录也不告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-31
 */
class GlobalExceptionHandlerExceptionAlarmTest {

    /**
     * 异常日志入口
     */
    private final ExceptionLogRecorder recorder = mock(ExceptionLogRecorder.class);

    /**
     * 被测异常处理器
     */
    private final GlobalExceptionHandler handler = new GlobalExceptionHandler(recorder, mock(ApiPayloadCapturer.class));

    @BeforeEach
    void setUpMessages() {
        I18nTestSupport.initialize();
    }

    @ParameterizedTest
    @CsvSource({
        "zh-CN, 此接口不支持该请求方法，请检查后重试",
        "en-US, This endpoint does not support the requested HTTP method. Check the method and try again"
    })
    void unsupportedMethodReturns405WithAllowedMethodsWithoutAlarm(String language, String message) throws Exception {
        SysPlatformUserService service = mock(SysPlatformUserService.class);
        MockMvcBuilders.standaloneSetup(new SysPlatformUserController(service))
            .setControllerAdvice(handler).build()
            .perform(get("/sys/platform-user/page").header(HttpHeaders.ACCEPT_LANGUAGE, language))
            .andExpect(status().isMethodNotAllowed())
            .andExpect(header().string(HttpHeaders.ALLOW, "POST"))
            .andExpect(jsonPath("$.code").value(ResultCode.BAD_REQUEST.getCode()))
            .andExpect(jsonPath("$.success").value(false))
            .andExpect(jsonPath("$.message").value(message));

        verifyNoInteractions(recorder, service);
    }

    @Test
    void unhandledExceptionAlarmsAndReturnsServerError() throws Exception {
        IllegalStateException ex = new IllegalStateException("boom");

        ResponseEntity<R<Void>> response = handler.handleException(ex);

        assertEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        verify(recorder).recordUnhandled(ex);
        verify(recorder, never()).record(any());
    }

    @Test
    void businessExceptionDoesNotAlarm() throws Exception {
        handler.handleBizException(BizException.of(ResultCode.BAD_REQUEST));
        handler.handleException(BizException.of(ResultCode.INTERNAL_ERROR));

        verify(recorder, never()).recordUnhandled(any());
    }

    @Test
    void rateLimitReturnsTooManyRequestsWithoutRecordingException() {
        ResponseEntity<R<Void>> response = handler.handleBizException(BizException.of(ResultCode.RATE_LIMIT_EXCEEDED));

        assertEquals(HttpStatus.TOO_MANY_REQUESTS, response.getStatusCode());
        assertEquals(ResultCode.RATE_LIMIT_EXCEEDED.getCode(), response.getBody().code());
        verifyNoInteractions(recorder);
    }

    @Test
    void wrappedBusinessExceptionDoesNotAlarm() throws Exception {
        Exception wrapped = new MyBatisSystemException("update failed",
            new PersistenceException(BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED)));

        handler.handleException(wrapped);

        verify(recorder, never()).recordUnhandled(any());
    }

    @Test
    void clientErrorsDoNotAlarm() {
        handler.handleMissingServletRequestParameterException(new MissingServletRequestParameterException("id", "Long"));
        handler.handleMissingResource(new NoResourceFoundException(HttpMethod.GET, "/sys/missing", "No static resource"));

        verify(recorder, never()).recordUnhandled(any());
    }

    @Test
    void clientDisconnectIsRethrownWithoutRecordOrAlarm() {
        List<Exception> disconnects = List.of(
            new AsyncRequestNotUsableException("ServletOutputStream failed to flush"),
            new ClientAbortException(),
            new IOException("Broken pipe"));

        for (Exception ex : disconnects) {
            assertSame(ex, assertThrows(Exception.class, () -> handler.handleException(ex)));
        }
        verifyNoInteractions(recorder);
    }
}
