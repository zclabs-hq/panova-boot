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

import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 平台规则声明的业务变量，同时是数据库变量声明 JSON 的元素
 *
 * @param code 变量编码，规则内唯一
 * @param name 变量名称，原文或 i18n 键
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@JsonInclude(JsonInclude.Include.NON_NULL)
@Schema(title = "业务变量", description = "平台规则声明的业务变量，取号时由调用方传入。")
public record SysCodeVariableDTO(
    @Schema(title = "变量编码", description = "与 CodeVariables 中的常量一致。", example = "billType") String code,
    @Schema(title = "变量名称", description = "原文或 i18n 键。", example = "code.var.bill-type") String name)
    implements Serializable {

    @Serial
    private static final long serialVersionUID = -4319827761125520388L;

}
