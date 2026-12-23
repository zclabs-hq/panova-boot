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

import java.util.Locale;
import java.util.Set;

/**
 * 一次上传生效的限制，由调用方从业务配置转换而来
 *
 * @param allowedExtensions 允许的扩展名，小写且不带点；无扩展名的文件不在其中时拒绝
 * @param maxSizeBytes      单个文件的字节上限
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record FileUploadRulesDTO(Set<String> allowedExtensions, long maxSizeBytes) {

    /**
     * 复制白名单，避免调用方后续修改影响本次上传
     */
    public FileUploadRulesDTO {
        allowedExtensions = Set.copyOf(allowedExtensions);
    }

    /**
     * 扩展名是否允许上传
     *
     * @param extension 小写扩展名，无扩展名时为空串
     * @return {@code boolean} 在白名单中时为 true
     * @author payne.zhuang
     * @since 1.0.0 - 2026-08-01
     */
    public boolean allows(String extension) {
        return extension != null && allowedExtensions.contains(extension.toLowerCase(Locale.ROOT));
    }
}
