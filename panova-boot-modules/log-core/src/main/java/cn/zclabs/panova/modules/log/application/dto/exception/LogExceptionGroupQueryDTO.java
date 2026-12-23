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

import io.swagger.v3.oas.annotations.media.Schema;

import java.io.Serial;

/**
 * 异常聚合请求，沿用事件查询字段，使用独立的表格配置与个人视图
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-04
 */
@Schema(title = "异常日志聚合查询")
public class LogExceptionGroupQueryDTO extends LogExceptionQueryDTO {

    @Serial
    private static final long serialVersionUID = -8331626224010869029L;

}
