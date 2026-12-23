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

package cn.zclabs.panova.modules.system.controller.vo.tenant;

import io.swagger.v3.oas.annotations.media.Schema;

import java.time.LocalDate;

/**
 * 当前工作区订阅状态，不包含额度配置
 *
 * @param expiredDate 订阅到期日
 * @param graceUntil  最后可用日
 * @param expiring    是否进入到期提醒窗口
 * @param grace       是否正在宽限期
 * @param expired     是否已不可进入
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Schema(title = "当前租户订阅状态", description = "当前租户的订阅期限和提醒状态，按 Asia/Shanghai 时区判断日期")
public record SysTenantSubscriptionStatusVO(
    @Schema(title = "到期日期", description = "订阅到期日，到期当天仍有效；为空表示不限期") LocalDate expiredDate,
    @Schema(title = "宽限期截止日", description = "到期日加当前套餐宽限天数，该日仍可进入租户；不限期时为空") LocalDate graceUntil,
    @Schema(title = "即将到期", description = "到期日在今天至未来 N 天内时为 true，包含起止日期；N 取平台消息设置中最大的到期提醒天数，未配置时为 7") boolean expiring,
    @Schema(title = "处于宽限期", description = "已过到期日且尚未超过宽限期截止日时为 true") boolean grace,
    @Schema(title = "已过期", description = "已超过到期日及宽限期、不可再进入租户时为 true") boolean expired) {
}
