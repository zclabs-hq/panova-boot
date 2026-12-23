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

package cn.zclabs.panova.infrastructure.web;

import jakarta.servlet.http.HttpServletRequest;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import java.io.IOException;
import java.io.InputStream;
import java.io.Serial;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * Servlet 请求工具，提供当前请求、媒体类型判断和限长正文读取
 * 定时任务、消息消费等非 HTTP 线程取不到请求，返回 null 由调用方处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-10
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class HttpRequestUtils {

    /**
     * 判断媒体类型是否为 application/json，字符集只接受省略或 UTF-8
     *
     * @param contentType Content-Type
     * @return {@code boolean} 媒体类型和字符集是否符合要求
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static boolean isJsonUtf8(String contentType) {
        if (contentType == null) {
            return false;
        }
        try {
            MediaType mediaType = MediaType.parseMediaType(contentType);
            return MediaType.APPLICATION_JSON.equalsTypeAndSubtype(mediaType)
                && (mediaType.getCharset() == null || StandardCharsets.UTF_8.equals(mediaType.getCharset()));
        } catch (IllegalArgumentException ex) {
            return false;
        }
    }

    /**
     * 按字节读取正文，最多读取上限加一个字节，防止未知长度的请求耗尽内存
     *
     * @param request  请求
     * @param maxBytes 正文字节上限，范围为 0 到 Integer.MAX_VALUE - 1
     * @return {@code byte[]} 正文
     * @throws BodyTooLargeException 声明长度或实际长度超过上限时抛出
     * @throws IOException           读取失败时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static byte[] readBody(HttpServletRequest request, int maxBytes) throws IOException {
        if (maxBytes < 0 || maxBytes == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("正文上限必须在 0 到 Integer.MAX_VALUE - 1 之间");
        }
        if (request.getContentLengthLong() > maxBytes) {
            throw new BodyTooLargeException();
        }
        try (InputStream input = request.getInputStream()) {
            byte[] body = input.readNBytes(maxBytes + 1);
            if (body.length > maxBytes) {
                throw new BodyTooLargeException();
            }
            return body;
        }
    }

    /**
     * 正文长度超过读取上限，由调用方映射为对应接口的错误
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static class BodyTooLargeException extends IOException {

        @Serial
        private static final long serialVersionUID = -2696190260072776463L;
    }

    /**
     * 返回当前线程绑定的 Servlet 请求
     * 当前线程没有请求属性，或请求属性不是 {@link ServletRequestAttributes} 时返回 null
     *
     * @return {@link HttpServletRequest} 当前请求；不存在时为 null
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-10
     */
    public static HttpServletRequest currentRequest() {
        return RequestContextHolder.getRequestAttributes() instanceof ServletRequestAttributes attributes
            ? attributes.getRequest()
            : null;
    }

    /**
     * 读取绑定在当前请求属性上的缓存 Map，不存在时创建并绑定；同一请求内重复读取复用同一份
     * 没有请求的线程（如后台任务）返回一次性 Map，调用方仍可正常读写但不会跨调用复用
     *
     * @param attributeName 请求属性名，建议用调用类全名加用途后缀，避免冲突
     * @param <K>           缓存键类型
     * @param <V>           缓存值类型
     * @return {@link Map} 请求级缓存
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    @SuppressWarnings("unchecked")
    public static <K, V> Map<K, V> requestScopedMap(String attributeName) {
        HttpServletRequest request = currentRequest();
        if (request == null) {
            return new HashMap<>();
        }
        if (request.getAttribute(attributeName) instanceof Map<?, ?> map) {
            return (Map<K, V>) map;
        }
        Map<K, V> created = new HashMap<>();
        request.setAttribute(attributeName, created);
        return created;
    }
}
