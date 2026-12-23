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
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;

/**
 * 租户生命周期状态更新请求对象：取值 0/1/2，区别于通用的 {@code SysEnableStatusUpdateDTO}，租户在启用/禁用之外还有归档状态
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@Schema(title = "租户生命周期状态更新请求", description = "用于提交租户生命周期状态的更新信息。")
public class SysTenantStatusUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 8432682098715340725L;

    /**
     * 目标状态：0-禁用 1-启用 2-归档（不可逆）
     */
    @NotNull(message = "{system.tenant.validation.status.required}")
    @Min(value = 0, message = "{system.tenant.validation.status.invalid}")
    @Max(value = 2, message = "{system.tenant.validation.status.invalid}")
    @Schema(title = "目标状态", description = "目标状态：0 表示禁用，1 表示启用，2 表示归档（不可逆）。", example = "1")
    private Integer status;

    /**
     * 租户乐观锁版本号（归档时必填，启停可选）
     */
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "租户乐观锁版本号；归档为不可逆操作，必须提交打开页面时取得的版本号。")
    private Integer version;
}
