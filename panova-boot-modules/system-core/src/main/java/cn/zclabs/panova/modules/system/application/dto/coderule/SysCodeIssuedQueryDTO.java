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

import cn.zclabs.panova.common.core.PageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 已发编号分页查询
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@Schema(title = "已发编号分页查询请求")
public class SysCodeIssuedQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 4618297053317482956L;

    /**
     * 规则编码
     */
    @NotBlank(message = "{code.rule.validation.rule-code.required}")
    @Size(max = 64, message = "{code.rule.validation.rule-code.size}")
    @Schema(title = "规则编码", example = "sales.order")
    private String ruleCode;

    /**
     * 编号，模糊匹配
     */
    @Schema(title = "编号", description = "模糊匹配", example = "SO20261014")
    private String codeValue;
}
