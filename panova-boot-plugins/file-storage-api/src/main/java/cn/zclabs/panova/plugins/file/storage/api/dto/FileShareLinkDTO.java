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

import io.swagger.v3.oas.annotations.media.Schema;
import org.jspecify.annotations.NonNull;

import java.time.Instant;

/**
 * 本次分享的地址和实际到期时间；不得写入日志或持久化
 *
 * @param url       仅供本次返回使用的预签名链接
 * @param expiresAt 签名器确定的实际到期时刻
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
@Schema(title = "分享链接")
public record FileShareLinkDTO(
    @Schema(title = "预签名链接") String url,
    @Schema(title = "到期时间") Instant expiresAt) {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    @Override
    public @NonNull String toString() {
        return "FileShareLinkDTO[redacted]";
    }
}
