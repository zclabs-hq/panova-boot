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
import cn.dev33.satoken.exception.NotPermissionException;
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import org.junit.jupiter.api.Test;
import org.springframework.context.support.StaticMessageSource;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

/**
 * 401、403 属于正常提醒，只记异常日志，不交给告警
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-31
 */
class SaTokenExceptionHandlerAlarmTest {

    @Test
    void authenticationAndAuthorizationFailuresDoNotAlarm() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);
        ExceptionLogRecorder recorder = mock(ExceptionLogRecorder.class);
        SaTokenExceptionHandler handler = new SaTokenExceptionHandler(recorder);

        handler.handleSaTokenException(new NotLoginException("未提供令牌", "login", NotLoginException.NOT_TOKEN));
        handler.handleSaTokenException(new NotPermissionException("sys:user:add"));

        verify(recorder, times(2)).record(any());
        verify(recorder, never()).recordUnhandled(any());
    }
}
