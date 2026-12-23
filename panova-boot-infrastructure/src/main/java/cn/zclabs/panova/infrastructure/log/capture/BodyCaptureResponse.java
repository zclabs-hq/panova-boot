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

import lombok.Getter;
import lombok.extern.slf4j.Slf4j;
import org.jspecify.annotations.NonNull;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.client.ClientHttpResponse;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 在调用方通过 read 读取出站响应时保存有界副本，不预读或限制原响应流
 * skip 跳过的字节不进入副本，读取计数表示经过包装流 read 的字节数，不一定等于完整正文长度
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Slf4j
public final class BodyCaptureResponse implements ClientHttpResponse {

    /**
     * 业务实际读取和关闭的原始 HTTP 响应
     */
    private final ClientHttpResponse delegate;

    /**
     * 包装时读取的响应状态码
     */
    private final HttpStatusCode statusCode;

    /**
     * 包装时读取的响应状态文本
     */
    private final String statusText;

    /**
     * 旁路保存已读取正文的有界缓冲区
     */
    private final LimitedBodyBuffer bodyBuffer;

    /**
     * 按需创建的正文流，读取时同步收集日志副本
     */
    private volatile InputStream body;

    /**
     * 保证原始响应只关闭一次
     */
    private final AtomicBoolean closed = new AtomicBoolean();

    /**
     * 正文读取失败时保存的异常
     */
    @Getter
    private volatile IOException readFailure;

    /**
     * 业务读取是否已经到达正文末尾
     */
    @Getter
    private volatile boolean reachedEof;

    /**
     * 包装原响应，状态码先读下来，正文等到调用方读取时再复制给日志
     * 读状态失败会关闭原响应再抛出
     *
     * @param delegate 原响应
     * @param maxBytes 日志采集字节上限
     * @throws IOException 读状态失败
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public BodyCaptureResponse(ClientHttpResponse delegate, int maxBytes) throws IOException {
        this.delegate = delegate;
        this.bodyBuffer = new LimitedBodyBuffer(maxBytes);
        try {
            this.statusCode = delegate.getStatusCode();
            this.statusText = delegate.getStatusText();
        } catch (IOException | RuntimeException ex) {
            delegate.close();
            throw ex;
        }
    }

    /**
     * 已采集的响应正文前缀
     *
     * @return {@code byte[]} 已保存的正文前缀副本
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public byte[] capturedBytes() {
        return bodyBuffer.captured();
    }

    /**
     * 调用方实际读过的字节
     *
     * @return {@code long} 观察字节
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    public long observedBytes() {
        return bodyBuffer.getObserved();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public @NonNull HttpStatusCode getStatusCode() {
        return statusCode;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public @NonNull String getStatusText() {
        return statusText;
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public @NonNull HttpHeaders getHeaders() {
        return delegate.getHeaders();
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public synchronized @NonNull InputStream getBody() throws IOException {
        if (body == null) {
            body = new CapturingInputStream(delegate.getBody(), bodyBuffer, this);
        }
        return body;
    }

    /**
     * 关闭正文流和原响应
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        InputStream capturedBody = body;
        if (capturedBody != null) {
            try {
                capturedBody.close();
            } catch (IOException ex) {
                log.debug("关闭出站响应流失败", ex);
            }
        }
        delegate.close();
    }

    /**
     * 转发原始读取结果，同时保存已读取前缀，记录 IOException 和读到 EOF 的状态
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-05-03
     */
    private static final class CapturingInputStream extends FilterInputStream {

        /**
         * 旁路保存已读取正文的有界缓冲区
         */
        private final LimitedBodyBuffer bodyBuffer;

        /**
         * 接收正文读取失败和 EOF 状态的响应包装对象
         */
        private final BodyCaptureResponse owner;

        /**
         * 绑定原正文流
         *
         * @param in         原正文
         * @param bodyBuffer 日志正文采集缓冲区
         * @param owner      记下读失败和 EOF
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        private CapturingInputStream(InputStream in, LimitedBodyBuffer bodyBuffer, BodyCaptureResponse owner) {
            super(in);
            this.bodyBuffer = bodyBuffer;
            this.owner = owner;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public int read() throws IOException {
            try {
                int value = in.read();
                if (value >= 0) {
                    bodyBuffer.accept(value);
                } else {
                    owner.reachedEof = true;
                }
                return value;
            } catch (IOException ex) {
                owner.readFailure = ex;
                throw ex;
            }
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-05-03
         */
        @Override
        public int read(byte @NonNull [] buffer, int offset, int length) throws IOException {
            try {
                int count = in.read(buffer, offset, length);
                if (count > 0) {
                    bodyBuffer.accept(buffer, offset, count);
                } else if (count < 0) {
                    owner.reachedEof = true;
                }
                return count;
            } catch (IOException ex) {
                owner.readFailure = ex;
                throw ex;
            }
        }
    }
}
