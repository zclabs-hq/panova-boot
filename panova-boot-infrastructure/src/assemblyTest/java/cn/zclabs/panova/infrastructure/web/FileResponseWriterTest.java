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
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.*;

import static org.assertj.core.api.Assertions.*;

/**
 * 原件片段、中文文件名、有界传输，以及按文件内容写出后关闭流的测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-16
 */
class FileResponseWriterTest {
    @Test
    void partialResponseUsesActualRangeAndStopsAtLength() throws Exception {
        var response = new MockHttpServletResponse();
        var content = new FileResponseWriter.Content(new ByteArrayInputStream(new byte[]{2, 3, 4}), "中文 文件.pdf",
            "application/pdf");
        FileResponseWriter.write(response, content, new FileResponseWriter.ByteRange(4, 1, 2, true), true);
        assertThat(response.getStatus()).isEqualTo(206);
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 1-2/4");
        assertThat(response.getHeader("Content-Disposition")).contains("filename*=UTF-8''");
        assertThat(response.getContentAsByteArray()).containsExactly(2, 3);
        assertThat(response.getHeader("Cache-Control")).contains("no-store");
    }

    @Test
    void emptyOriginalAndEarlyEofAreDistinct() throws Exception {
        var response = new MockHttpServletResponse();
        var empty = new FileResponseWriter.Content(InputStream.nullInputStream(), "empty", "application/octet-stream");
        FileResponseWriter.write(response, empty, new FileResponseWriter.ByteRange(0, 0, 0, false), false);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(response.getHeader("Content-Disposition")).startsWith("attachment");
        var missing = new FileResponseWriter.Content(InputStream.nullInputStream(), "missing", "application/octet-stream");
        assertThatThrownBy(() -> FileResponseWriter.write(new MockHttpServletResponse(), missing,
            new FileResponseWriter.ByteRange(2, 0, 2, false), false)).isInstanceOf(EOFException.class);
    }

    @Test
    void byteRangeRejectsOutOfBoundsValues() {
        assertThatThrownBy(() -> new FileResponseWriter.ByteRange(-1, 0, 0, false))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FileResponseWriter.ByteRange(4, -1, 1, true))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FileResponseWriter.ByteRange(4, 3, 2, true))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FileResponseWriter.ByteRange(4, 1, Long.MAX_VALUE, true))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new FileResponseWriter.ByteRange(4, 4, 0, true))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatCode(() -> new FileResponseWriter.ByteRange(4, 3, 1, true)).doesNotThrowAnyException();
        assertThatCode(() -> new FileResponseWriter.ByteRange(0, 0, 0, false)).doesNotThrowAnyException();
    }

    @Test
    void writeAndCloseUsesTheContentRangeAndClosesTheStream() throws Exception {
        var response = new MockHttpServletResponse();
        var stream = new TrackedStream(new byte[]{2, 3, 4});
        FileResponseWriter.writeAndClose(response, new TestContent(stream, "签名.png", "image/png", 4, 1, 2, true), false);
        assertThat(response.getStatus()).isEqualTo(206);
        assertThat(response.getHeader("Content-Range")).isEqualTo("bytes 1-2/4");
        assertThat(response.getHeader("Content-Disposition")).startsWith("inline");
        assertThat(response.getContentAsByteArray()).containsExactly(2, 3);
        assertThat(stream.closed).isTrue();

        var shortStream = new TrackedStream(new byte[]{1});
        assertThatThrownBy(() -> FileResponseWriter.writeAndClose(new MockHttpServletResponse(),
            new TestContent(shortStream, "short.csv", "text/csv", 2, 0, 2, false), true))
            .isInstanceOf(EOFException.class);
        assertThat(shortStream.closed).isTrue();
    }

    /**
     * 记录是否已关闭的输入流
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private static final class TrackedStream extends ByteArrayInputStream {

        /** 是否已关闭 */
        private boolean closed;

        /**
         * 用给定字节创建
         *
         * @param bytes 流中的字节
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-16
         */
        private TrackedStream(byte[] bytes) {
            super(bytes);
        }

        /**
         * 关闭并记下状态
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-16
         */
        @Override
        public void close() {
            closed = true;
        }
    }

    /**
     * 测试用的文件内容
     *
     * @param stream   输入流
     * @param name     文件名
     * @param mimeType 内容类型
     * @param size     完整大小
     * @param offset   起始字节
     * @param length   写出字节数
     * @param partial  是否部分内容
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-16
     */
    private record TestContent(InputStream stream, String name, String mimeType, long size, long offset, long length,
                               boolean partial) implements FileContent {

        /**
         * 关闭输入流
         *
         * @throws IOException 关闭失败
         * @author payne.zhuang
         * @since 1.0.0 - 2026-08-16
         */
        @Override
        public void close() throws IOException {
            stream.close();
        }
    }
}
