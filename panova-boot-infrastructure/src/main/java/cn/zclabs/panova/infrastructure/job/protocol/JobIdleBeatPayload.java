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
 * 调度中心调用执行器 {@code /idleBeat} 的忙碌检测请求
 *
 * @param jobId 待检测的任务 ID
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-11
 */
public record JobIdleBeatPayload(int jobId) {
}
