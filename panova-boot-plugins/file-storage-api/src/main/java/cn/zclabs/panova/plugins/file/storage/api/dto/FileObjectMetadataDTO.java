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

/**
 * 对象元数据，写入、直传签名时由调用方给出，查询时由存储返回
 *
 * @param size               实际字节数，不得为负
 * @param contentType        内容类型
 * @param contentDisposition 下载时使用的 Content-Disposition；无需下载文件名、存储不支持或未保存时为 null
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-01
 */
public record FileObjectMetadataDTO(long size, String contentType, String contentDisposition) {
}
