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

package cn.zclabs.panova.modules.system.api.file.dto;

import java.time.Instant;

/**
 * 供业务用例展示的文件记录，不暴露物理位置
 *
 * @param id             文件 ID
 * @param originalName   原始文件名
 * @param extension      小写扩展名
 * @param mimeType       校验后的内容类型
 * @param fileType       分类代码
 * @param sizeBytes      实际字节数
 * @param storageCode    存储配置标识
 * @param businessModule 可选模块
 * @param businessType   可选业务类型
 * @param businessId     可选业务记录 ID
 * @param businessNo     可选业务单号
 * @param category       附件类型，业务没有声明附件类型时为空
 * @param version        当前文件版本
 * @param createdAt      成功登记的时刻
 * @param createdBy      上传人 ID
 * @param createdByName  上传人名称
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
public record FileRecordDTO(
    Long id,
    String originalName,
    String extension,
    String mimeType,
    String fileType,
    long sizeBytes,
    String storageCode,
    String businessModule,
    String businessType,
    Long businessId,
    String businessNo,
    String category,
    Integer version,
    Instant createdAt,
    Long createdBy,
    String createdByName
) {
}
