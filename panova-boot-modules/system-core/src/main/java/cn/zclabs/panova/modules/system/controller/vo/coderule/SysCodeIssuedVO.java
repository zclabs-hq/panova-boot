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
import java.time.Instant;

/**
 * 一个已发出的编号
 *
 * @param codeValue 编号
 * @param issuedAt  发出时间
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "已发编号", description = "规则发出的编号和发出时间。")
public record SysCodeIssuedVO(
    @Schema(title = "编号") String codeValue,
    @Schema(title = "发出时间") Instant issuedAt) implements Serializable {

    @Serial
    private static final long serialVersionUID = 2953084716620391547L;

}
