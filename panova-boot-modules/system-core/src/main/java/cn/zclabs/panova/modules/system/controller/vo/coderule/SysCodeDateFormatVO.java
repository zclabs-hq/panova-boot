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
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;

/**
 * 日期段可选的格式
 *
 * @param code       格式标识，作为日期段的 format 提交
 * @param example    以当前日期生成的示例
 * @param weekOnly   是否只能用于按周重置
 * @param coversYear 是否包含日历年
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Builder
@Schema(title = "日期格式", description = "日期段允许使用的格式。")
public record SysCodeDateFormatVO(
    @Schema(title = "格式标识") String code,
    @Schema(title = "输出示例") String example,
    @Schema(title = "仅限按周重置") boolean weekOnly,
    @Schema(title = "包含日历年") boolean coversYear) implements Serializable {

    @Serial
    private static final long serialVersionUID = 2907418865530217749L;

}
