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

package cn.zclabs.panova.plugins.job.scheduler.bridge.dto;

import jakarta.validation.constraints.Min;

/**
 * 按行读取执行日志的请求
 *
 * @param fromLineNum 起始行号，省略时从第一行读取
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobLogTailQueryDTO(@Min(1) Integer fromLineNum) {
}
