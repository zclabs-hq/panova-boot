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
import lombok.Builder;

/**
 * 租户配额用量
 *
 * @param code       配额编码
 * @param period     统计月份，实时用量为空串
 * @param planLimit  套餐额度，负一不限
 * @param limit      生效额度，负一不限
 * @param overridden 是否有单独配置
 * @param used       已用量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Schema(title = "租户配额用量", description = "单项配额的套餐默认值、租户生效值与已用量")
@Builder
public record SysTenantUsageVO(
    @Schema(title = "配额编码", description = "配额种类标识，如 member.count、file.storage-bytes、message.sms-monthly 或 message.email-monthly")
    String code,
    @Schema(title = "统计月份", description = "月度配额按 Asia/Shanghai 时区返回 yyyy-MM；成员数和文件空间为空字符串") String period,
    @Schema(title = "套餐额度", description = "套餐配置的默认上限，-1 表示不限，0 表示无额度") long planLimit,
    @Schema(title = "生效额度", description = "优先使用租户单独配置，否则继承套餐；-1 表示不限，0 表示无额度") long limit,
    @Schema(title = "单独配置", description = "租户为该项配额设置了覆盖值时为 true，即使与套餐值相同") boolean overridden,
    @Schema(title = "已用量", description = "成员为启用人数，文件为持久文件字节数，短信和邮件为当月成功受理的投递数") long used) {
}
