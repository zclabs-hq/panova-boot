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

package cn.zclabs.panova.modules.system.application.dto.tenant;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import tools.jackson.databind.JsonNode;

/**
 * 仅调整租户配额，不覆盖其他租户资料
 *
 * @param quotaOverrides 单独额度
 * @param version        租户版本
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Schema(title = "调整租户配额", description = "更新租户的配额覆盖值，提交时校验租户版本")
public record SysTenantQuotaUpdateDTO(
    @Schema(title = "单独配额", description = "按配额编码配置整数，缺少项继承套餐；-1 表示不限，0 表示无额度，正数表示上限，各项不接受 null")
    @NotNull(message = "{system.tenant.validation.quotas.required}") JsonNode quotaOverrides,
    @Schema(title = "版本号", description = "读取租户时返回的版本号，用于检测并发修改")
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}") Integer version) {
}
