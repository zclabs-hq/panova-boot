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

package cn.zclabs.panova.modules.system.application.dto.file;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;
import jakarta.validation.constraints.Size;

/**
 * 准备上传的一个文件，大小由浏览器读取，上传完成后按实际对象再核对
 *
 * @param name 原始文件名
 * @param size 声明的字节数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
public record SysFileUploadItemDTO(
    @NotBlank @Size(max = 255) String name,
    @NotNull @PositiveOrZero Long size
) {
}
