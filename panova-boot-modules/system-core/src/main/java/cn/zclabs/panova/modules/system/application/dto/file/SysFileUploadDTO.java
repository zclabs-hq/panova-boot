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

import lombok.Builder;

/**
 * 一次上传的文件名和业务归属，供后台上传接口和跨模块文件接口共用；存储由租户配置决定
 *
 * @param name           原始文件名
 * @param businessModule 可选业务模块
 * @param businessType   可选业务类型
 * @param businessId     可选业务记录 ID
 * @param businessNo     可选业务单号
 * @param category       可选附件类型，必须属于业务声明的附件类型
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
@Builder(toBuilder = true)
public record SysFileUploadDTO(
    String name,
    String businessModule,
    String businessType,
    Long businessId,
    String businessNo,
    String category
) {
}
