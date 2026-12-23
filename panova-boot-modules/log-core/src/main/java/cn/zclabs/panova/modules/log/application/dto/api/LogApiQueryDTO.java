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

package cn.zclabs.panova.modules.log.application.dto.api;

import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 接口日志查询条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@Getter
@Setter
@Schema(title = "接口日志查询条件", description = "接口日志查询条件。")
public class LogApiQueryDTO extends LogQueryDTO {

    @Serial
    private static final long serialVersionUID = -2579029894651010339L;

    /**
     * 接口名称
     */
    @Schema(title = "接口名称")
    private String actionName;

    /**
     * 结果
     */
    @Schema(title = "结果", description = "按 result 精确匹配。", example = "FAILURE")
    private String result;

}
