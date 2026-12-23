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

import java.util.List;

/**
 * 执行器向调度中心 {@code /api/callback} 汇报执行结果的批量载荷
 *
 * @param callbackList 本次汇报的执行结果集合
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-04
 */
public record JobCallbackPayload(List<JobCallbackItemPayload> callbackList) {
}
