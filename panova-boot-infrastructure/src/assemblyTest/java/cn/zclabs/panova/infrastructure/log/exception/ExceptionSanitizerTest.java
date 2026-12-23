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

import cn.zclabs.panova.common.constants.Chars;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 异常消息与堆栈的脱敏和截断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-05
 */
class ExceptionSanitizerTest {

    /**
     * 不触发截断的字节上限
     */
    private static final int LARGE_LIMIT = 65536;

    @Test
    void sanitizeMessageUsesPlaceholderWhenMessageMissing() {
        assertEquals(Chars.PLACEHOLDER, ExceptionSanitizer.sanitizeMessage(null, LARGE_LIMIT));
        assertEquals(Chars.PLACEHOLDER, ExceptionSanitizer.sanitizeMessage("", LARGE_LIMIT));
        assertEquals(Chars.PLACEHOLDER, ExceptionSanitizer.sanitizeMessage("   ", LARGE_LIMIT));
    }

    @Test
    void sanitizeMessageRedactsSensitiveAssignmentsAndKeepsPhone() {
        String message = ExceptionSanitizer.sanitizeMessage(
            "duplicate key Detail: Key (password)=(s3cret) already exists token=abc phone=13800138000", LARGE_LIMIT);
        assertTrue(message.contains("Key (password)=(***)"));
        assertTrue(message.contains("token=***"));
        assertTrue(message.contains("phone=13800138000"));
        assertFalse(message.contains("s3cret"));
        assertFalse(message.contains("abc"));
    }

    @Test
    void sanitizeMessageKeepsQuotesAndCutsAtUtf8Boundary() {
        assertEquals("secret=\"***\" token='***' name='a b'",
            ExceptionSanitizer.redact("secret=\"x y\" token='c d' name='a b'"));
        assertEquals("异常", ExceptionSanitizer.sanitizeMessage("异常消息", 7));
    }

    @Test
    void jwtWithoutKeyIsMaskedInMessageAndStack() {
        String jwt = "eyJhbGciOiJIUzI1NiJ9.eyJsb2dpbklkIjoiMSJ9.c2lnbmF0dXJlLXZhbHVl";
        RuntimeException cause = new IllegalStateException("token 无效：" + jwt);

        assertEquals("token 无效：***", ExceptionSanitizer.sanitizeMessage(cause.getMessage(), LARGE_LIMIT));
        ExceptionSanitizer.SanitizedStackTrace stack =
            ExceptionSanitizer.sanitizeStackTrace(new RuntimeException("未登录", cause), LARGE_LIMIT);
        assertFalse(stack.text().contains(jwt));
        assertTrue(stack.text().contains("token 无效：***"));
        assertEquals("版本 eyJabc.def 不是令牌", ExceptionSanitizer.redact("版本 eyJabc.def 不是令牌"));
    }

    @Test
    void stackTraceRedactsSensitiveMessagesOnCauseAndSuppressed() {
        RuntimeException cause = new IllegalStateException("token=abc-secret");
        RuntimeException suppressed = new IllegalArgumentException("authorization=Bearer leak");
        RuntimeException top = new RuntimeException("password=s3cret-value", cause);
        top.addSuppressed(suppressed);

        ExceptionSanitizer.SanitizedStackTrace stack = ExceptionSanitizer.sanitizeStackTrace(top, LARGE_LIMIT);
        assertFalse(stack.truncated());
        assertFalse(stack.text().contains("s3cret-value"));
        assertFalse(stack.text().contains("abc-secret"));
        assertFalse(stack.text().contains("Bearer leak"));
        assertTrue(stack.text().contains("password=***"));
        assertTrue(stack.text().contains("token=***"));
        assertTrue(stack.text().contains("authorization=***"));
        assertTrue(stack.text().contains("Caused by:"));
        assertTrue(stack.text().contains("Suppressed:"));
        assertSame("password=s3cret-value", top.getMessage());
        assertSame("token=abc-secret", cause.getMessage());
    }

    @Test
    void longStackIsTruncatedWithinLimit() {
        IllegalStateException ex = new IllegalStateException("x");
        StackTraceElement[] frames = new StackTraceElement[80];
        for (int i = 0; i < frames.length; i++) {
            frames[i] = new StackTraceElement("cn.zclabs.panova.Foo", "m", "Foo.java", i);
        }
        ex.setStackTrace(frames);

        ExceptionSanitizer.SanitizedStackTrace stack = ExceptionSanitizer.sanitizeStackTrace(ex, 1024);
        assertTrue(stack.truncated());
        assertTrue(stack.text().contains("[已截断 "));
        assertTrue(stack.text().startsWith("java.lang.IllegalStateException: x"));
        assertTrue(stack.text().getBytes(StandardCharsets.UTF_8).length <= 1024);
    }
}
