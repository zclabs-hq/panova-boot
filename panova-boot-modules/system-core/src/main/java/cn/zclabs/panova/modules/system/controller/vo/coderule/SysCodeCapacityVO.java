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
 * 周期容量，用于展示“按年重置，3 位流水，每年最多 999 个”
 *
 * @param resetCycle     重置周期
 * @param sequenceLength 流水位数
 * @param start          起始值
 * @param step           步长
 * @param padding        是否补零
 * @param maxCount       位数内每个周期最多发出的编号数
 * @param overflowPolicy 超位处理，EXPAND 扩位，REJECT 拒绝
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Schema(title = "周期容量", description = "规则在每个计数周期内的编号容量。")
public record SysCodeCapacityVO(
    @Schema(title = "重置周期") String resetCycle,
    @Schema(title = "流水位数") int sequenceLength,
    @Schema(title = "起始值") long start,
    @Schema(title = "步长") long step,
    @Schema(title = "是否补零") boolean padding,
    @Schema(title = "每个周期最多编号数", description = "位数内能发出的数量，超出后按溢出策略处理。") long maxCount,
    @Schema(title = "溢出策略") String overflowPolicy) implements Serializable {

    @Serial
    private static final long serialVersionUID = -2290176534021188046L;

}
