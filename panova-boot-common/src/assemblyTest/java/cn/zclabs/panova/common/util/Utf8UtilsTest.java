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

package cn.zclabs.panova.common.util;

import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Arrays;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * UTF-8 按字节截取不切断字符
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
class Utf8UtilsTest {

    @Test
    void truncateKeepsWholeCodePoints() {
        String text = "ab中文😀";
        assertSame(text, Utf8Utils.truncate(text, 64));
        assertEquals("ab中", Utf8Utils.truncate(text, 7));
        assertEquals("ab中文", Utf8Utils.truncate(text, 10));
        assertEquals("", Utf8Utils.truncate(text, 0));
        assertNull(Utf8Utils.truncate(null, 4));
    }

    /**
     * 每个前缀长度都和按 String#getBytes 逐码点累计的结果一致，落单代理字符按 1 字节计
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    @Test
    void truncateMatchesGetBytesLengthIncludingLoneSurrogate() {
        String text = "a\uD800é中😀";
        for (int limit = 0; limit <= 12; limit++) {
            String cut = Utf8Utils.truncate(text, limit);
            int expected = 0;
            int end = 0;
            while (end < text.length()) {
                int codePoint = text.codePointAt(end);
                expected += Character.toString(codePoint).getBytes(StandardCharsets.UTF_8).length;
                if (expected > limit) {
                    break;
                }
                end += Character.charCount(codePoint);
            }
            assertEquals(text.substring(0, end), cut, "limit=%d".formatted(limit));
        }
    }

    @Test
    void prefixLengthDoesNotCutInsideCodePoint() {
        byte[] emoji = "😀".getBytes(StandardCharsets.UTF_8);
        assertEquals(4, emoji.length);
        assertEquals(0, Utf8Utils.prefixLength(emoji, 3));
        assertEquals(0, Utf8Utils.prefixLength(Arrays.copyOf(emoji, 3), 3));
        assertEquals(4, Utf8Utils.prefixLength(emoji, 4));
        byte[] gbkLike = {(byte) 0xE4, (byte) 0xB8};
        assertEquals(0, Utf8Utils.prefixLength(gbkLike, gbkLike.length));
    }

    @Test
    void suffixStartSkipsContinuationBytes() {
        byte[] raw = "a中b".getBytes(StandardCharsets.UTF_8);
        assertEquals(4, Utf8Utils.suffixStart(raw, 2));
        assertEquals(1, Utf8Utils.suffixStart(raw, 4));
        assertEquals(raw.length, Utf8Utils.suffixStart(raw, 0));
    }

    /**
     * 验证空输入、无 BOM 和带完整 UTF-8 BOM 的输入能否正确识别并去除 BOM
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    @Test
    void detectsAndStripsUtf8Bom() {
        assertFalse(Utf8Utils.hasBom(null));
        assertFalse(Utf8Utils.hasBom(new byte[]{(byte) 0xEF, (byte) 0xBB}));
        assertFalse(Utf8Utils.hasBom("plain".getBytes(StandardCharsets.UTF_8)));
        byte[] withBom = (Utf8Utils.BOM + "header").getBytes(StandardCharsets.UTF_8);
        assertTrue(Utf8Utils.hasBom(withBom));

        assertNull(Utf8Utils.stripBom(null));
        assertEquals("", Utf8Utils.stripBom(""));
        assertEquals("header", Utf8Utils.stripBom("header"));
        assertEquals("header", Utf8Utils.stripBom(Utf8Utils.BOM + "header"));
    }
}
