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

package cn.zclabs.panova.modules.system.infrastructure.file;

import cn.zclabs.panova.plugins.file.storage.api.dto.FilePresignedPutDTO;
import org.jspecify.annotations.NonNull;

/**
 * 浏览器直传的对象键和预签名请求；对象键记入上传任务，预签名请求只返回给浏览器
 *
 * @param objectKey 已加配置前缀的对象键
 * @param request   预签名 PUT 请求
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
public record PresignedUpload(String objectKey, FilePresignedPutDTO request) {

    /**
     * {@inheritDoc}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-08
     */
    @Override
    public @NonNull String toString() {
        return "PresignedUpload[redacted]";
    }
}
