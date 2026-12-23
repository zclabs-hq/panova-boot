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

import cn.zclabs.panova.common.core.FileContent;
import jakarta.servlet.http.HttpServletResponse;
import lombok.Builder;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;

import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/**
 * 把原件片段或缩略图写入 HTTP 响应，并设置内容类型、缓存和安全响应头
 * 不解析 Range 请求或定位输入流，原件流由调用方关闭
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
public final class FileResponseWriter {

    /**
     * 复制原件时的缓冲区大小
     */
    private static final int COPY_BUFFER_BYTES = 64 * 1024;

    /**
     * 缩略图的浏览器私有缓存时长；同一文件 ID 的内容不会变化
     */
    private static final long IMAGE_CACHE_SECONDS = 86_400;

    /**
     * 原件响应的缓存指令，要求缓存方不存储响应
     */
    private static final String NO_STORE_CACHE_CONTROL = "private, no-store";

    /**
     * 缩略图响应的缓存策略模板，参数为缓存秒数
     */
    private static final String IMAGE_CACHE_CONTROL_TEMPLATE = "private, max-age=%d";

    /**
     * 字节范围单位，用于 {@code Accept-Ranges} 和 {@code Content-Range}
     */
    private static final String BYTES_RANGE_UNIT = "bytes";

    /**
     * {@code Content-Range} 模板，参数依次为起始位置、结束位置（含）和总长度
     */
    private static final String CONTENT_RANGE_TEMPLATE = BYTES_RANGE_UNIT + " %d-%d/%d";

    private FileResponseWriter() {
    }

    /**
     * 设置响应头后，从输入流当前位置复制 range.length 个字节
     * 调用方须提前定位到 range.offset；流提前结束时抛出 EOFException，已写出的内容不会撤回
     *
     * @param response HTTP 响应
     * @param content  已定位到片段起点的原件流、文件名和 MIME
     * @param range    本次输出的字节范围
     * @param download 是否以附件方式下载
     * @throws IOException 读取或写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static void write(HttpServletResponse response, Content content, ByteRange range, boolean download)
        throws IOException {
        // 1. 设置状态码、安全响应头和不存储原件的缓存指令
        response.setStatus(range.partial() ? HttpStatus.PARTIAL_CONTENT.value() : HttpStatus.OK.value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, NO_STORE_CACHE_CONTROL);
        setSecurityHeaders(response);

        // 2. 声明支持范围请求；206 响应写入本次片段的实际范围
        response.setHeader(HttpHeaders.ACCEPT_RANGES, BYTES_RANGE_UNIT);
        if (range.partial()) {
            response.setHeader(HttpHeaders.CONTENT_RANGE, CONTENT_RANGE_TEMPLATE.formatted(range.offset(), range.lastBytePosition(), range.size()));
        }

        // 3. 内容类型、文件名和长度；无法识别类型的文件强制按附件下载，避免浏览器内联打开
        response.setContentType(content.mime());
        response.setHeader(HttpHeaders.CONTENT_DISPOSITION, contentDisposition(content.name(), content.mime(), download));
        response.setContentLengthLong(range.length());

        // 4. 从输入流当前位置按声明长度复制，原件不足时抛出异常
        copyExactly(content.input(), response.getOutputStream(), range.length());
    }

    /**
     * 按文件内容自带的读取范围写出，写完或失败后都关闭输入流；业务接口返回文件时统一用这个方法
     *
     * @param response HTTP 响应
     * @param content  文件内容和读取范围，写出后关闭
     * @param download 是否强制按附件下载，否则可识别类型的文件在浏览器内联打开
     * @throws IOException 读取、写出或关闭失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static void writeAndClose(HttpServletResponse response, FileContent content, boolean download)
        throws IOException {
        try (content) {
            var range = ByteRange.builder().size(content.size()).offset(content.offset()).length(content.length())
                .partial(content.partial()).build();
            write(response, new Content(content.stream(), content.name(), content.mimeType()), range, download);
        }
    }

    /**
     * 输出小图片，例如缩略图，允许浏览器私有缓存
     *
     * @param response HTTP 响应
     * @param content  图片字节
     * @param mime     图片 MIME
     * @throws IOException 写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public static void writeCachedImage(HttpServletResponse response, byte[] content, String mime) throws IOException {
        response.setStatus(HttpStatus.OK.value());
        response.setHeader(HttpHeaders.CACHE_CONTROL, IMAGE_CACHE_CONTROL_TEMPLATE.formatted(IMAGE_CACHE_SECONDS));
        setSecurityHeaders(response);
        response.setContentType(mime);
        response.setContentLength(content.length);
        response.getOutputStream().write(content);
    }

    /**
     * 生成 {@code Content-Disposition}：显式下载或通用二进制类型使用附件，其余内联展示；文件名按 UTF-8 编码
     *
     * @param name     原始文件名
     * @param mime     服务端识别的 MIME
     * @param download 是否以附件方式下载
     * @return {@link String} 响应头取值
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static String contentDisposition(String name, String mime, boolean download) {
        boolean attachment = download || MediaType.APPLICATION_OCTET_STREAM_VALUE.equals(mime);
        ContentDisposition.Builder builder = attachment ? ContentDisposition.attachment() : ContentDisposition.inline();
        return builder.filename(name, StandardCharsets.UTF_8).build().toString();
    }

    /**
     * 从输入流复制恰好 length 个字节到输出流，输入提前结束时抛出 {@link EOFException}
     *
     * @param input  原件流
     * @param output 响应输出流
     * @param length 需要复制的字节数
     * @throws IOException 读取或写出失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static void copyExactly(InputStream input, OutputStream output, long length) throws IOException {
        byte[] buffer = new byte[COPY_BUFFER_BYTES];
        long remaining = length;
        while (remaining > 0) {
            int read = input.read(buffer, 0, (int) Math.min(buffer.length, remaining));
            if (read < 0) {
                throw new EOFException("原件长度不足，剩余 %d 字节未读取".formatted(remaining));
            }
            output.write(buffer, 0, read);
            remaining -= read;
        }
    }

    /**
     * 设置 nosniff、no-referrer 和 CSP sandbox 响应头，限制浏览器嗅探、来源传递和内容执行
     *
     * @param response HTTP 响应
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static void setSecurityHeaders(HttpServletResponse response) {
        response.setHeader("X-Content-Type-Options", "nosniff");
        response.setHeader("Referrer-Policy", "no-referrer");
        response.setHeader("Content-Security-Policy", "sandbox");
    }

    /**
     * 要输出的原件
     *
     * @param input 已定位到片段起点的原件流，由调用方关闭
     * @param name  原始文件名
     * @param mime  服务端识别的 MIME
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    public record Content(InputStream input, String name, String mime) {
    }

    /**
     * 本次输出的字节范围
     *
     * @param size    原件总字节数
     * @param offset  起始字节位置
     * @param length  本次输出的字节数
     * @param partial 是否为 206 部分内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    @Builder
    public record ByteRange(long size, long offset, long length, boolean partial) {

        /**
         * 校验范围不越界；用户请求的 Range 已由上游按 416 处理，这里只拦截调用方的编程错误
         *
         * @throws IllegalArgumentException 范围为负、超出原件，或部分内容响应的长度为零
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-16
         */
        public ByteRange {
            // 1. 总长度、起始位置和输出长度都不能为负
            if (size < 0 || offset < 0 || length < 0) {
                throw new IllegalArgumentException(
                    "字节范围不能为负: size=%d, offset=%d, length=%d".formatted(size, offset, length));
            }

            // 2. 片段不能超出原件；用减法比较，避免 offset + length 溢出
            if (offset > size - length) {
                throw new IllegalArgumentException(
                    "字节范围超出原件: size=%d, offset=%d, length=%d".formatted(size, offset, length));
            }

            // 3. 206 响应必须至少包含一个字节，否则 Content-Range 的结束位置无效
            if (partial && length == 0) {
                throw new IllegalArgumentException("部分内容响应的长度必须大于零: size=%d, offset=%d".formatted(size, offset));
            }
        }

        /**
         * 本次片段最后一个字节的位置（闭区间），用于 {@code Content-Range}
         *
         * @return {@code long} 结束位置
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-16
         */
        long lastBytePosition() {
            return offset + length - 1;
        }
    }
}
