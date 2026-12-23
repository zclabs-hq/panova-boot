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
import cn.zclabs.panova.infrastructure.i18n.I18nUtils;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import cn.zclabs.panova.infrastructure.log.exception.ExceptionLogRecorder;
import org.apache.ibatis.exceptions.PersistenceException;
import org.junit.jupiter.api.Test;
import org.mybatis.spring.MyBatisSystemException;
import org.springframework.context.support.StaticMessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.util.Locale;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.mockito.Mockito.mock;

/**
 * 被框架包装的业务异常仍按业务错误码响应，其他异常保持服务器错误
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class GlobalExceptionHandlerWrappedBizExceptionTest {

    /**
     * 被测异常处理器
     */
    private final GlobalExceptionHandler handler = handler();

    @Test
    void dataScopeDenialWrappedByMyBatisKeepsBusinessCode() throws Exception {
        BizException denial = BizException.of(ResultCode.DATA_SCOPE_RUNTIME_DENIED);
        Exception wrapped = new MyBatisSystemException("update failed", new PersistenceException(denial));

        ResponseEntity<R<Void>> response = handler.handleException(wrapped);

        assertEquals(ResultCode.DATA_SCOPE_RUNTIME_DENIED.getCode(), response.getBody().code());
        assertEquals(ResultCodeHttpStatusMapper.toHttpStatus(ResultCode.DATA_SCOPE_RUNTIME_DENIED.getCode()),
            response.getStatusCode());
        assertNotEquals(HttpStatus.INTERNAL_SERVER_ERROR, response.getStatusCode());
        assertEquals("没有操作该数据的权限，请联系管理员调整数据权限", response.getBody().message());
    }

    @Test
    void exceptionWithoutBusinessCauseStaysInternalError() throws Exception {
        ResponseEntity<R<Void>> response = handler.handleException(
            new MyBatisSystemException("update failed", new PersistenceException(new IllegalStateException("db"))));

        assertEquals(ResultCode.INTERNAL_ERROR.getCode(), response.getBody().code());
    }

    /**
     * 使用静态消息源初始化国际化工具后创建处理器
     *
     * @return {@link GlobalExceptionHandler} 处理器
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-11
     */
    private static GlobalExceptionHandler handler() {
        StaticMessageSource messages = new StaticMessageSource();
        messages.addMessage(ResultCode.DATA_SCOPE_RUNTIME_DENIED.getMessageKey(), Locale.getDefault(),
            "没有操作该数据的权限，请联系管理员调整数据权限");
        messages.setUseCodeAsDefaultMessage(true);
        new I18nUtils(messages);
        return new GlobalExceptionHandler(mock(ExceptionLogRecorder.class), mock(ApiPayloadCapturer.class));
    }
}
