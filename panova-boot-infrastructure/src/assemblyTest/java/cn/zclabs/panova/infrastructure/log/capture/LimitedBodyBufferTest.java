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

package cn.zclabs.panova.infrastructure.log.capture;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 旁路只留上限内的前缀，观察字节按实际写出累计
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
class LimitedBodyBufferTest {

    @Test
    void keepsPrefixAndCountsObserved() {
        LimitedBodyBuffer bodyBuffer = new LimitedBodyBuffer(4);
        bodyBuffer.accept("hello-world".getBytes(StandardCharsets.UTF_8), 0, 11);
        assertEquals(11, bodyBuffer.getObserved());
        assertEquals("hell", new String(bodyBuffer.captured(), StandardCharsets.UTF_8));
    }

    @Test
    void observedSaturatesInsteadOfWrapping() {
        assertEquals(Long.MAX_VALUE, LimitedBodyBuffer.saturateAdd(Long.MAX_VALUE - 8, 20));
        assertEquals(30, LimitedBodyBuffer.saturateAdd(10, 20));
    }

    @Test
    void capturedKeepsRawBytesWithoutUtf8Trim() {
        LimitedBodyBuffer bodyBuffer = new LimitedBodyBuffer(2);
        byte[] zhong = "中".getBytes(StandardCharsets.UTF_8);
        bodyBuffer.accept(zhong, 0, zhong.length);
        assertEquals(3, bodyBuffer.getObserved());
        assertEquals(2, bodyBuffer.captured().length);
    }

    @Test
    void capturedKeepsCompleteGbkWhenLastByteLooksLikeUtf8Continuation() {
        byte[] gbkLike = {(byte) 0xE4, (byte) 0xB8};
        LimitedBodyBuffer bodyBuffer = new LimitedBodyBuffer(gbkLike.length);
        bodyBuffer.accept(gbkLike, 0, gbkLike.length);
        assertEquals(2, bodyBuffer.getObserved());
        assertArrayEquals(gbkLike, bodyBuffer.captured());
    }
}
