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
import java.util.Map;

/**
 * 计数键及其当前流水值
 *
 * @param periodValue  周期值，不重置时为空字符串
 * @param dimensions   各维度的输出值，键为变量编码，没有维度时为空
 * @param currentValue 当前流水值（已用掉的最大号）
 * @param nextCode     下一个编号，计数键与当前规则不匹配或规则不可用时为空
 * @param updatedAt    最近一次取号或设置的时间，设置后立即返回的结果为空
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "编码计数", description = "计数键、当前流水值和下一个编号。")
public record SysCodeSequenceVO(
    @Schema(title = "周期值") String periodValue,
    @Schema(title = "维度值") Map<String, String> dimensions,
    @Schema(title = "当前流水值") long currentValue,
    @Schema(title = "下一个编号") String nextCode,
    @Schema(title = "更新时间") Instant updatedAt) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1186024570938813226L;

}
