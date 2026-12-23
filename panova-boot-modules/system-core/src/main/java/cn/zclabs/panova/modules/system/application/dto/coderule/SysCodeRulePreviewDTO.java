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
import jakarta.validation.constraints.NotNull;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 预览请求，使用未保存的规则，不占号，变量不取值
 *
 * @param ruleCode  规则编码，最大长度或业务变量为空时取同编码平台规则的值
 * @param maxLength 编号最大长度，仅平台侧编辑平台规则时传入
 * @param variables 业务变量声明，仅平台侧编辑平台规则时传入
 * @param config    待预览的规则配置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "编码规则预览请求", description = "用于在页面上实时预览未保存的规则。")
public record SysCodeRulePreviewDTO(
    @NotBlank(message = "{code.rule.validation.rule-code.required}")
    @Schema(title = "规则编码", description = "平台规则的规则编码。", example = "sales.order") String ruleCode,
    @Schema(title = "编号最大长度", description = "仅平台侧编辑平台规则时传入。", example = "32") Integer maxLength,
    @Schema(title = "业务变量", description = "仅平台侧编辑平台规则时传入。") List<@Valid @NotNull(message = "{code.rule.validation.variable.required}") SysCodeVariableDTO> variables,
    @NotNull(message = "{code.rule.validation.config.required}")
    @Valid
    @Schema(title = "规则配置", description = "待预览的规则配置。") SysCodeRuleConfigDTO config)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 4430286195172904187L;

}
