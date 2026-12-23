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

package cn.zclabs.panova.modules.system.domain.model;

import java.time.LocalDate;

/**
 * 按日统计的新增租户数量读模型
 *
 * @param date  统计日期（Asia/Shanghai）
 * @param count 当日新增租户数
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
public record TenantDailyGrowth(LocalDate date, long count) {
}
