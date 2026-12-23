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

/**
 * 通过上传规则检查的待上传文件，准备阶段生成，确认阶段据此核对实际对象
 *
 * @param name      校验后的原始文件名
 * @param extension 允许上传的小写扩展名
 * @param mimeType  按扩展名确定的内容类型
 * @param size      声明的字节数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-08
 */
public record CheckedUpload(String name, String extension, String mimeType, long size) {
}
