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
import jakarta.validation.constraints.NotBlank;

import java.io.Serial;
import java.io.Serializable;

/**
 * 从平台规则新增租户规则请求
 *
 * @param ruleCode 平台规则编码
 * @param config   租户规则配置，为空时原样复制平台规则的配置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "新增租户规则请求", description = "选择一条平台规则，复制配置后保存为租户规则。")
public record SysCodeTenantRuleCreateDTO(
    @NotBlank(message = "{code.rule.validation.rule-code.required}")
    @Schema(title = "规则编码", description = "平台规则的规则编码。", example = "sales.order") String ruleCode,
    @Valid
    @Schema(title = "规则配置", description = "为空时原样复制平台规则的配置。") SysCodeRuleConfigDTO config)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 1720539964181703458L;

}
