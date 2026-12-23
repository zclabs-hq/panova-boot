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

package cn.zclabs.panova.modules.system.controller.vo.coderule;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 规则可用的变量，含内置变量和平台规则声明的业务变量
 *
 * @param code        变量编码
 * @param name        变量名称，原文或 i18n 键
 * @param displayName 按当前语言翻译的名称，不是词条时同 name
 * @param builtIn     是否内置变量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "编码规则变量", description = "内置变量从会话取值，业务变量由调用方传入。")
public record SysCodeVariableVO(
    @Schema(title = "变量编码") String code,
    @Schema(title = "变量名称", description = "原文或 i18n 键。") String name,
    @Schema(title = "显示名称", description = "按当前语言翻译后的名称。") String displayName,
    @Schema(title = "是否内置") boolean builtIn) implements Serializable {

    @Serial
    private static final long serialVersionUID = -6275510318902146634L;

}
