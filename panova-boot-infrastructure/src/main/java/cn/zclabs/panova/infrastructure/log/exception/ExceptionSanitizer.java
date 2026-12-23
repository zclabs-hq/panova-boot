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
import cn.zclabs.panova.common.util.Utf8Utils;
import cn.zclabs.panova.infrastructure.log.capture.ApiPayloadCapturer;
import org.apache.commons.lang3.StringUtils;

import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 异常消息和堆栈的脱敏与截断，敏感键沿用接口正文采集的规则，长度按 UTF-8 字节计算
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
final class ExceptionSanitizer {

    /**
     * 识别异常消息中的键值片段，供敏感值遮罩使用
     */
    private static final Pattern ASSIGNED_VALUE = Pattern.compile(
        "([\"']?)([A-Za-z][A-Za-z0-9_.-]{0,128})\\1(\\s*[:=]\\s*)(?:\"([^\"]*)\"|'([^']*)'|([^\\s,;)\"]+))");

    /**
     * 识别 PostgreSQL 错误详情中的列名和值
     */
    private static final Pattern PG_DETAIL_KEY = Pattern.compile(
        "(?i)(Key\\s*\\()([A-Za-z0-9_]+)(\\)=\\()([^)]*)(\\))");

    /**
     * 识别 JWT 形态的令牌，即首段以 eyJ 开头的三段 base64url；
     * Sa-Token 未登录消息中的令牌跟在全角冒号后面，没有可识别的键名
     */
    private static final Pattern JWT = Pattern.compile("\\beyJ[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]+\\.[A-Za-z0-9_-]*");

    /**
     * 堆栈截断时头部占的份数
     */
    private static final int STACK_HEAD_PARTS = 3;

    /**
     * 堆栈截断时头尾合计的份数
     */
    private static final int STACK_TOTAL_PARTS = 4;

    private ExceptionSanitizer() {
    }

    /**
     * 处理后的堆栈文本
     *
     * @param text      脱敏并截断后的文本
     * @param truncated 是否截断过
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    record SanitizedStackTrace(String text, boolean truncated) {
    }

    /**
     * 异常消息脱敏后按字节上限保留完整的 UTF-8 前缀，消息为空白时返回占位符
     *
     * @param message  原始消息，业务异常传入翻译后的文案，可空
     * @param maxBytes 字节上限
     * @return {@link String} 消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static String sanitizeMessage(String message, int maxBytes) {
        if (StringUtils.isBlank(message)) {
            return Chars.PLACEHOLDER;
        }
        return Utf8Utils.truncate(redact(message), maxBytes);
    }

    /**
     * 打印堆栈并替换其中各层异常消息的敏感值，超过字节上限时保留头尾、中间换成截断标记
     * 不修改原 {@link Throwable}
     *
     * @param ex       异常
     * @param maxBytes 字节上限
     * @return {@link SanitizedStackTrace} 堆栈文本及是否截断
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static SanitizedStackTrace sanitizeStackTrace(Throwable ex, int maxBytes) {
        // 1. 按 JVM 原样打印后只替换各层消息，栈帧里的类名不会被误当成敏感键
        StringWriter writer = new StringWriter();
        ex.printStackTrace(new PrintWriter(writer));
        String stack = redactMessages(ex, writer.toString());
        byte[] raw = stack.getBytes(StandardCharsets.UTF_8);
        if (raw.length <= maxBytes) {
            return new SanitizedStackTrace(stack, false);
        }

        // 2. 按全文长度预留标记空间，这是标记可能的最大长度，换成实际省略字节数后总长不会超过上限
        int budget = Math.max(0, maxBytes - truncationMarker(raw.length).length);
        int headEnd = Utf8Utils.prefixLength(raw, budget * STACK_HEAD_PARTS / STACK_TOTAL_PARTS);
        int tailStart = Math.max(headEnd, Utf8Utils.suffixStart(raw, budget - headEnd));
        String text = "%s%s%s".formatted(
            new String(raw, 0, headEnd, StandardCharsets.UTF_8),
            new String(truncationMarker(tailStart - headEnd), StandardCharsets.UTF_8),
            new String(raw, tailStart, raw.length - tailStart, StandardCharsets.UTF_8));
        return new SanitizedStackTrace(text, true);
    }

    /**
     * 替换消息中敏感键对应的值，包括键值赋值和单列 PostgreSQL 约束详情，并遮住 JWT 形态的令牌
     * 只处理正则能识别的片段，不解析任意消息格式
     *
     * @param message 原始消息
     * @return {@link String} 脱敏后的消息
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    static String redact(String message) {
        // 1. PostgreSQL 约束详情 Key (列)=(值)，只遮值
        Matcher detail = PG_DETAIL_KEY.matcher(message);
        StringBuilder builder = new StringBuilder();
        while (detail.find()) {
            if (ApiPayloadCapturer.isSensitiveKey(detail.group(2))) {
                detail.appendReplacement(builder, Matcher.quoteReplacement("%s%s%s%s%s".formatted(
                    detail.group(1), detail.group(2), detail.group(3), Chars.MASK, detail.group(5))));
            }
        }
        detail.appendTail(builder);

        // 2. key=value 或 key: value，值带引号时保留引号
        Matcher assigned = ASSIGNED_VALUE.matcher(builder.toString());
        StringBuilder result = new StringBuilder();
        while (assigned.find()) {
            if (!ApiPayloadCapturer.isSensitiveKey(assigned.group(2))) {
                continue;
            }
            String quote = assigned.group(4) != null ? Chars.DOUBLE_QUOTE
                : assigned.group(5) != null ? Chars.SINGLE_QUOTE : Chars.EMPTY;
            assigned.appendReplacement(result, Matcher.quoteReplacement("%s%s%s%s%s%s%s".formatted(
                assigned.group(1), assigned.group(2), assigned.group(1), assigned.group(3),
                quote, Chars.MASK, quote)));
        }
        assigned.appendTail(result);

        // 3. 没有键名的令牌整段遮住，堆栈中的各层消息也经过这里
        return JWT.matcher(result).replaceAll(Matcher.quoteReplacement(Chars.MASK));
    }

    /**
     * 遍历顶层、cause 和 suppressed 的消息，在打印好的堆栈里逐个替换为脱敏结果
     * 同一段消息在堆栈中出现多次时都会被替换
     *
     * @param ex    原异常，只读
     * @param stack {@link Throwable#printStackTrace()} 文本
     * @return {@link String} 脱敏后的堆栈
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static String redactMessages(Throwable ex, String stack) {
        String redacted = stack;
        IdentityHashMap<Throwable, Boolean> visited = new IdentityHashMap<>();
        ArrayDeque<Throwable> pending = new ArrayDeque<>();
        pending.add(ex);
        // 按对象身份去重，异常链出现环也不会死循环
        while (!pending.isEmpty()) {
            Throwable current = pending.removeFirst();
            if (visited.put(current, Boolean.TRUE) != null) {
                continue;
            }
            String message = current.getMessage();
            if (StringUtils.isNotEmpty(message)) {
                String masked = redact(message);
                if (!masked.equals(message)) {
                    redacted = redacted.replace(message, masked);
                }
            }
            if (current.getCause() != null) {
                pending.add(current.getCause());
            }
            Collections.addAll(pending, current.getSuppressed());
        }
        return redacted;
    }

    /**
     * 组装截断标记
     *
     * @param removedBytes 省略的字节数
     * @return {@code byte[]} 标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-04
     */
    private static byte[] truncationMarker(int removedBytes) {
        return "\n... [已截断 %d 字节] ...\n".formatted(removedBytes).getBytes(StandardCharsets.UTF_8);
    }
}
