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
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 新建平台规则请求
 *
 * @param ruleCode  规则编码，创建后不可改
 * @param ruleName  规则名称，原文或 i18n 键
 * @param maxLength 编号最大长度，与业务表编号字段长度一致
 * @param variables 业务变量声明
 * @param config    规则配置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "新建平台规则请求", description = "规则编码、名称、最大长度、业务变量和规则配置。")
public record SysCodeRuleCreateDTO(
    @NotBlank(message = "{code.rule.validation.rule-code.required}")
    @Size(max = 64, message = "{code.rule.validation.rule-code.size}")
    @Schema(title = "规则编码", description = "与 CodeRules 中的常量一致，创建后不能修改。", example = "sales.order") String ruleCode,
    @NotBlank(message = "{code.rule.validation.rule-name.required}")
    @Size(max = 128, message = "{code.rule.validation.rule-name.size}")
    @Schema(title = "规则名称", description = "原文或 i18n 键。", example = "code.rule.sales.order") String ruleName,
    @NotNull(message = "{code.rule.validation.max-length.required}")
    @Schema(title = "编号最大长度", description = "1 到 255。", example = "32") Integer maxLength,
    @Schema(title = "业务变量", description = "取号时由调用方传入的变量声明，缺省为空。") List<@Valid @NotNull(message = "{code.rule.validation.variable.required}") SysCodeVariableDTO> variables,
    @NotNull(message = "{code.rule.validation.config.required}")
    @Valid
    @Schema(title = "规则配置", description = "段和规则级配置。") SysCodeRuleConfigDTO config)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = 5240716190342816633L;

}
