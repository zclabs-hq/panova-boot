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

package cn.zclabs.panova.infrastructure.job.protocol;

/**
 * 调度中心调用执行器 {@code /log} 的日志读取请求
 *
 * @param logId       执行记录 ID
 * @param logDateTime 触发时间戳（毫秒）
 * @param fromLineNum 起始行号（从 1 开始）
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-18
 */
public record JobLogQueryPayload(long logId, long logDateTime, int fromLineNum) {
}
