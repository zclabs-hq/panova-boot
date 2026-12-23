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
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.capture.ApiLogDraft;
import cn.zclabs.panova.infrastructure.log.LogProperties;
import tools.jackson.databind.json.JsonMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.validation.BindException;
import org.springframework.validation.FieldError;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

/**
 * 校验失败把脱敏后的被拒字段值写入接口日志草稿，不改用户提示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
class GlobalExceptionHandlerApiLogTest {

    @AfterEach
    void tearDown() {
        RequestContextHolder.resetRequestAttributes();
    }

    @Test
    void bindExceptionSavesSanitizedRejectedValues() {
        MockHttpServletRequest request = new MockHttpServletRequest();
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(request));
        ApiLogDraft draft = ApiLogDraft.start(request, null);
        GlobalExceptionHandler handler = new GlobalExceptionHandler(
            mock(ExceptionLogRecorder.class), new ApiPayloadCapturer(new LogProperties(), JsonMapper.builder().build()));
        BindException exception = new BindException(new Object(), "form");
        exception.addError(new FieldError("form", "password", "plain-secret", false, null, null, "提交的信息不完整，请检查后重试"));
        exception.addError(new FieldError("form", "name", "zhang", false, null, null, "ignored"));

        ResponseEntity<R<Void>> response = handler.handleBindException(exception);

        assertEquals("提交的信息不完整，请检查后重试", response.getBody().message());
        assertEquals("40000", draft.getBizCode());
        String requestBody = draft.getRequestBody().text();
        assertFalse(requestBody.contains("plain-secret"));
        assertTrue(requestBody.contains("***"));
        assertTrue(requestBody.contains("zhang"));
    }
}
