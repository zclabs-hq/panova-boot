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

package cn.zclabs.panova.plugins.log.storage.api.dto;

import lombok.Builder;

import java.time.LocalDate;

/**
 * 平台工作台每天的接口和系统异常数，以及最后一天的登录统计
 *
 * @param date              平台时区的日期
 * @param apiCount          接口数
 * @param exceptionCount    系统异常数
 * @param loginCount        登录总数，仅统计最后一天
 * @param loginFailureCount 失败或被拒的登录数，仅统计最后一天
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-06
 */
@Builder
public record LogDashboardDayDTO(LocalDate date, long apiCount, long exceptionCount,
                                 long loginCount, long loginFailureCount) {
}
