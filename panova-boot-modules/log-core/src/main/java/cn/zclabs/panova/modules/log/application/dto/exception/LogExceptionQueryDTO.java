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

package cn.zclabs.panova.modules.log.application.dto.exception;

import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 异常日志查询条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Getter
@Setter
@Schema(title = "异常日志查询条件", description = "异常日志查询条件。")
public class LogExceptionQueryDTO extends LogQueryDTO {

    @Serial
    private static final long serialVersionUID = 6830926127669003235L;

    /**
     * 异常类型
     */
    @Schema(title = "异常类型", description = "按 exception_type 精确匹配。", example = "BUSINESS")
    private String exceptionType;

    /**
     * 异常类，右模糊
     */
    @Schema(title = "异常类", description = "按 exception_class 右模糊匹配。", example = "cn.zclabs.panova.common.exception")
    private String exceptionClass;

    /**
     * 指纹
     */
    @Schema(title = "指纹", description = "按 fingerprint 精确匹配。")
    private String fingerprint;

}
