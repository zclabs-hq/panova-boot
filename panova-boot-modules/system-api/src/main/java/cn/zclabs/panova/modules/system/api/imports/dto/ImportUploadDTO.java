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

package cn.zclabs.panova.modules.system.api.imports.dto;

import java.io.InputStream;

/**
 * 通过代码提交的单个导入文件
 *
 * @param fileName  原始文件名
 * @param sizeBytes 文件大小（字节）
 * @param input     文件输入流
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-13
 */
public record ImportUploadDTO(
    String fileName,
    long sizeBytes,
    InputStream input
) {
}
