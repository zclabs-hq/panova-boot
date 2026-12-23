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
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 修改平台规则请求，规则编码不可改
 *
 * @param id        平台规则 ID
 * @param ruleName  规则名称，原文或 i18n 键
 * @param maxLength 编号最大长度
 * @param variables 业务变量声明
 * @param config    规则配置
 * @param version   乐观锁版本号
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "修改平台规则请求", description = "规则编码不能修改，其余内容整体替换。")
public record SysCodeRuleUpdateDTO(
    @NotNull(message = "{common.validation.value.required}")
    @Schema(title = "主键", description = "打开表单时读取到的平台规则 ID。") Long id,
    @NotBlank(message = "{code.rule.validation.rule-name.required}")
    @Size(max = 128, message = "{code.rule.validation.rule-name.size}")
    @Schema(title = "规则名称", description = "原文或 i18n 键。", example = "code.rule.sales.order") String ruleName,
    @NotNull(message = "{code.rule.validation.max-length.required}")
    @Schema(title = "编号最大长度", description = "1 到 255。", example = "32") Integer maxLength,
    @Schema(title = "业务变量", description = "取号时由调用方传入的变量声明，缺省为空。") List<@Valid @NotNull(message = "{code.rule.validation.variable.required}") SysCodeVariableDTO> variables,
    @NotNull(message = "{code.rule.validation.config.required}")
    @Valid
    @Schema(title = "规则配置", description = "段和规则级配置。") SysCodeRuleConfigDTO config,
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "打开表单时读取到的乐观锁版本号。", example = "0") Integer version)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = -3908611275024993317L;

}
