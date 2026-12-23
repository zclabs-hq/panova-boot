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

package cn.zclabs.panova.plugins.file.storage.api.dto;

import org.jspecify.annotations.NonNull;

import java.time.Instant;
import java.util.Map;

/**
 * 浏览器直传使用的预签名 PUT 请求；链接含签名，不得写入日志或持久化
 *
 * @param url       预签名地址
 * @param headers   浏览器必须原样携带的请求头，不含 Host 和 Content-Length，两者由浏览器按地址和内容自动发送
 * @param expiresAt 签名器确认的到期时刻
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record FilePresignedPutDTO(String url, Map<String, String> headers, Instant expiresAt) {

    /**
     * 复制请求头，避免调用方后续修改
     */
    public FilePresignedPutDTO {
        headers = Map.copyOf(headers);
    }

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public @NonNull String toString() {
        return "FilePresignedPutDTO[redacted]";
    }
}
