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

import org.apache.commons.lang3.Strings;

/**
 * 按 UTF-8 字节数截取文本，截断点总落在完整字符边界上，不会把多字节字符切成半个
 * 只看字节结构判断边界，不校验整段输入是否为合法 UTF-8
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-03
 */
public final class Utf8Utils {

    /**
     * 识别 UTF-8 续字节时检查的高两位
     */
    private static final int CONTINUATION_MASK = 0xC0;

    /**
     * UTF-8 续字节的二进制前缀 10
     */
    private static final int CONTINUATION_PREFIX = 0x80;

    /**
     * 将有符号字节按无符号值读取
     */
    private static final int UNSIGNED_BYTE_MASK = 0xFF;

    /**
     * 单字节字符的上界，不包含该值；码点和首字节都按它判断
     */
    private static final int ONE_BYTE_LIMIT = 0x80;

    /**
     * 两字节序列首字节的下界
     */
    private static final int TWO_BYTE_LEAD_MIN = 0xC0;

    /**
     * 两字节序列首字节的上界，不包含该值
     */
    private static final int TWO_BYTE_LEAD_LIMIT = 0xE0;

    /**
     * 三字节序列首字节的上界，不包含该值
     */
    private static final int THREE_BYTE_LEAD_LIMIT = 0xF0;

    /**
     * 四字节序列首字节的上界，不包含该值
     */
    private static final int FOUR_BYTE_LEAD_LIMIT = 0xF8;

    /**
     * 两字节编码的码点上界，不包含该值
     */
    private static final int TWO_BYTE_LIMIT = 0x800;

    /**
     * UTF-8 BOM 字符前缀
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final String BOM = "\uFEFF";

    /**
     * UTF-8 BOM 字节长度
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final int BOM_LENGTH = 3;

    /**
     * UTF-8 BOM 首字节
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final int BOM_BYTE_0 = 0xEF;

    /**
     * UTF-8 BOM 次字节
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final int BOM_BYTE_1 = 0xBB;

    /**
     * UTF-8 BOM 末字节
     *
     * @since 1.0.0 - 2026-12-13
     */
    public static final int BOM_BYTE_2 = 0xBF;

    /**
     * 三字节编码的码点上界，不包含该值
     */
    private static final int THREE_BYTE_LIMIT = 0x10000;

    private Utf8Utils() {
    }

    /**
     * 判断字节数组是否以 UTF-8 BOM 开头
     *
     * @param bytes 字节数组，允许为空
     * @return {@code boolean} 存在三字节 UTF-8 BOM 前缀时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static boolean hasBom(byte[] bytes) {
        return bytes != null
            && bytes.length >= BOM_LENGTH
            && (bytes[0] & UNSIGNED_BYTE_MASK) == BOM_BYTE_0
            && (bytes[1] & UNSIGNED_BYTE_MASK) == BOM_BYTE_1
            && (bytes[2] & UNSIGNED_BYTE_MASK) == BOM_BYTE_2;
    }

    /**
     * 去除文本开头的 UTF-8 BOM，没有 BOM 时原样返回
     *
     * @param text 原始文本，允许为空
     * @return {@link String} 去掉 BOM 后的文本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-13
     */
    public static String stripBom(String text) {
        return Strings.CS.removeStart(text, BOM);
    }

    /**
     * 按 UTF-8 字节上限截取文本前缀，未超限时原样返回
     * 落单的代理字符按 1 字节计算，与 {@link String#getBytes(java.nio.charset.Charset)} 把它替换成 {@code ?} 的结果一致
     *
     * @param text     原文，可为空
     * @param maxBytes 字节上限
     * @return {@link String} 不超过上限的完整字符前缀；原文为空时返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static String truncate(String text, int maxBytes) {
        if (text == null) {
            return null;
        }
        int bytes = 0;
        int end = 0;
        while (end < text.length()) {
            int codePoint = text.codePointAt(end);
            bytes += encodedLength(codePoint);
            if (bytes > maxBytes) {
                return text.substring(0, end);
            }
            end += Character.charCount(codePoint);
        }
        return text;
    }

    /**
     * 从开头取不超过上限的字节，结尾回退到完整字符的边界
     *
     * @param raw      按 UTF-8 编码的字节
     * @param maxBytes 上限
     * @return {@code int} 可安全截取的长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static int prefixLength(byte[] raw, int maxBytes) {
        int end = Math.min(maxBytes, raw.length);
        if (end <= 0) {
            return 0;
        }
        int leadIndex = end;
        // 从截断边界往回越过续字节，找到最后一个字符的首字节
        while (leadIndex > 0 && (raw[leadIndex - 1] & CONTINUATION_MASK) == CONTINUATION_PREFIX) {
            leadIndex--;
        }
        if (leadIndex == 0) {
            return 0;
        }
        int needed = sequenceLength(raw[leadIndex - 1] & UNSIGNED_BYTE_MASK);
        if (needed < 0) {
            return leadIndex - 1;
        }
        int have = end - (leadIndex - 1);
        return have >= needed ? end : leadIndex - 1;
    }

    /**
     * 从结尾取不超过上限的字节，起点前移到完整字符的首字节，与 {@link #prefixLength} 对应
     *
     * @param raw      按 UTF-8 编码的字节
     * @param maxBytes 尾部上限
     * @return {@code int} 尾部起始下标；上限不大于 0 时返回数组长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    public static int suffixStart(byte[] raw, int maxBytes) {
        if (maxBytes <= 0 || raw.length == 0) {
            return raw.length;
        }
        int start = Math.max(0, raw.length - maxBytes);
        while (start < raw.length && (raw[start] & CONTINUATION_MASK) == CONTINUATION_PREFIX) {
            start++;
        }
        return start;
    }

    /**
     * 按首字节推断 UTF-8 序列长度，无法归类时返回 -1
     * 不检查最短编码、码点范围或后续字节内容
     *
     * @param lead 首字节
     * @return {@code int} 序列长度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static int sequenceLength(int lead) {
        if (lead < ONE_BYTE_LIMIT) {
            return 1;
        }
        if (lead < TWO_BYTE_LEAD_MIN) {
            return -1;
        }
        if (lead < TWO_BYTE_LEAD_LIMIT) {
            return 2;
        }
        if (lead < THREE_BYTE_LEAD_LIMIT) {
            return 3;
        }
        if (lead < FOUR_BYTE_LEAD_LIMIT) {
            return 4;
        }
        return -1;
    }

    /**
     * 单个码点编码成 UTF-8 后的字节数
     *
     * @param codePoint 码点
     * @return {@code int} 字节数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-03
     */
    private static int encodedLength(int codePoint) {
        if (codePoint < ONE_BYTE_LIMIT) {
            return 1;
        }
        if (codePoint < TWO_BYTE_LIMIT) {
            return 2;
        }
        if (codePoint < THREE_BYTE_LIMIT) {
            // 落单的代理字符编码时会被替换成 ?，只占 1 字节
            return Character.isSurrogate((char) codePoint) ? 1 : 3;
        }
        return 4;
    }
}
