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

package cn.zclabs.panova.modules.system.application.dto.coderule;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;

/**
 * 修改租户编码规则请求，需同时核对租户规则与所继承平台规则的 ID 及版本
 *
 * @param id                  租户规则 ID
 * @param config              新的规则配置
 * @param platformRuleId      所继承的平台规则 ID
 * @param platformRuleVersion 所继承的平台规则版本号
 * @param version             租户规则版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-20
 */
@Schema(title = "修改租户规则请求", description = "只能修改规则配置，并同时核对租户规则与所继承平台规则的 ID 和版本号。")
public record SysCodeTenantRuleUpdateDTO(
    @NotNull(message = "{common.validation.value.required}")
    @Schema(title = "租户规则 ID") Long id,
    @NotNull(message = "{code.rule.validation.config.required}")
    @Valid
    @Schema(title = "规则配置", description = "段和规则级配置。") SysCodeRuleConfigDTO config,
    @NotNull(message = "{common.validation.value.required}")
    @Schema(title = "平台规则 ID") Long platformRuleId,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "平台规则版本号", example = "0") Integer platformRuleVersion,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "租户规则版本号", example = "0") Integer version)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 4073619258143026195L;
}
