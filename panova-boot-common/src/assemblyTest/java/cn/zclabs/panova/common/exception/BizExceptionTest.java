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

package cn.zclabs.panova.common.exception;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.enums.ResultCode;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

/**
 * 异常消息保留消息键和参数，接口翻译所需的数据与异常链保持独立
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-11
 */
class BizExceptionTest {

    @Test
    void usesResultCodeKeyForDefaultMessage() {
        BizException exception = BizException.of(ResultCode.CONCURRENT_UPDATE);

        assertEquals("common.data.concurrent-update", exception.getMessage());
        assertEquals(ResultCode.CONCURRENT_UPDATE.getCode(), exception.getCode());
        assertSame(ResultCode.CONCURRENT_UPDATE, exception.getResultCode());
        assertNull(exception.getMessageKey());
        assertArrayEquals(new Object[0], exception.getMessageArgs());
    }

    @Test
    void explicitKeyOverridesResultCodeKey() {
        BizException exception = BizException.i18n(ResultCode.BAD_REQUEST, "system.login-session.not-found");

        assertEquals("system.login-session.not-found", exception.getMessage());
        assertEquals("system.login-session.not-found", exception.getMessageKey());
    }

    @Test
    void includesArgumentsWithoutChangingTranslationInput() {
        BizException exception = BizException.i18n("table.filter.required-query.missing", "query", "创建时间");

        assertEquals("table.filter.required-query.missing [query, 创建时间]", exception.getMessage());
        assertEquals("table.filter.required-query.missing", exception.getMessageKey());
        assertArrayEquals(new Object[]{"query", "创建时间"}, exception.getMessageArgs());
    }

    @Test
    void keepsCauseAndFormatsArguments() {
        IllegalStateException cause = new IllegalStateException("cause");
        BizException exception = BizException.i18n(ResultCode.INTERNAL_ERROR, "common.internal-error", cause, "detail");

        assertEquals("common.internal-error [detail]", exception.getMessage());
        assertSame(cause, exception.getCause());
    }

    @Test
    void argumentCopiesKeepMessageAndTranslationStable() {
        Object[] arguments = {50};
        BizException exception = BizException.i18n("table.filter.sort.max", arguments);
        arguments[0] = 100;
        exception.getMessageArgs()[0] = 200;

        assertEquals("table.filter.sort.max [50]", exception.getMessage());
        assertArrayEquals(new Object[]{50}, exception.getMessageArgs());
    }

    @ParameterizedTest
    @ValueSource(strings = {"", Chars.SPACE, "\t"})
    void blankKeyAndNullArgumentsUseResultCodeKey(String blankKey) {
        BizException exception = BizException.i18n(ResultCode.BAD_REQUEST, blankKey, (Object[]) null);

        assertEquals("common.bad-request", exception.getMessage());
        assertArrayEquals(new Object[0], exception.getMessageArgs());
    }
}
