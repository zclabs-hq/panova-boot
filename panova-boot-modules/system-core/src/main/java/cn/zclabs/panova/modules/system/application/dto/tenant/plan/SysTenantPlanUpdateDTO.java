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

package cn.zclabs.panova.modules.system.application.dto.tenant.plan;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 租户套餐更新请求，在创建字段基础上增加 ID 和版本号
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@Schema(title = "修改租户套餐", description = "更新套餐的菜单模板、默认配额和有效期设置，提交时校验套餐版本")
public class SysTenantPlanUpdateDTO extends SysTenantPlanCreateDTO {

    @Serial
    private static final long serialVersionUID = -2533665713213965571L;

    /**
     * 套餐 ID
     */
    @Schema(title = "套餐 ID", description = "待更新套餐的唯一编号")
    @NotNull(message = "{common.validation.value.required}")
    private Long id;

    /**
     * 版本号
     */
    @Schema(title = "版本号", description = "读取套餐时返回的版本号，用于检测并发修改")
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    private Integer version;

}
