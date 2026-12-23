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
 * 执行器回调调度中心的单条执行结果明细
 *
 * @param logId       执行记录 ID
 * @param logDateTime 触发时间戳（毫秒）
 * @param handleCode  执行结果码（200 成功，500 失败，502 超时）
 * @param handleMsg   执行结果说明
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public record JobCallbackItemPayload(long logId, long logDateTime, int handleCode, String handleMsg) {
}
