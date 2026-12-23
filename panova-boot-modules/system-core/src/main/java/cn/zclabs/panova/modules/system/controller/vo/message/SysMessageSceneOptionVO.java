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

package cn.zclabs.panova.modules.system.controller.vo.message;

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;
import java.io.Serializable;

/**
 * 场景可选项，例如人员基准、外部联系人和扩展接收人
 *
 * @param code 编码
 * @param name 名称，已按当前语言翻译
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Schema(title = "场景可选项", description = "人员基准、外部联系人或扩展接收人。")
public record SysMessageSceneOptionVO(
    @Schema(title = "编码", example = "creator") String code,
    @Schema(title = "名称", example = "制单人") String name) implements Serializable {

    @Serial
    private static final long serialVersionUID = 4471029386612037281L;

}
