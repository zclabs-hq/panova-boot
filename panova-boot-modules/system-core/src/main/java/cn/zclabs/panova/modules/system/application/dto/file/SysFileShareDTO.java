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

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

/**
 * 一次分享请求，时效不写入文件表
 *
 * @param fileId          目标文件 ID
 * @param durationSeconds 本次分享秒数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-08-15
 */
public record SysFileShareDTO(@NotNull @Positive Long fileId, @Positive long durationSeconds) {
}
