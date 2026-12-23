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

package cn.zclabs.panova.modules.system.controller.vo.file;

import lombok.Builder;

/**
 * 批量读取时返回的单张缩略图，图片内容在 JSON 中按 Base64 编码
 *
 * @param id          文件 ID
 * @param contentType 缩略图格式，固定为 image/jpeg
 * @param content     缩略图内容
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
@Builder
public record SysFileThumbnailVO(Long id, String contentType, byte[] content) {
}
