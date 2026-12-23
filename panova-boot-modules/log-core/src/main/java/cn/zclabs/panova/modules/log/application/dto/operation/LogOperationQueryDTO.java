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

package cn.zclabs.panova.modules.log.application.dto.operation;

import cn.zclabs.panova.modules.log.application.dto.LogQueryDTO;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.util.UUID;

/**
 * 操作日志查询条件
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Schema(title = "操作日志查询条件", description = "操作日志查询条件。")
public class LogOperationQueryDTO extends LogQueryDTO {

    @Serial
    private static final long serialVersionUID = 5621647370564289908L;

    /**
     * 业务单号
     */
    @Schema(title = "业务单号")
    private String bizNo;

    /**
     * 操作内容
     */
    @Schema(title = "操作内容")
    private String content;

    /**
     * 关联的入站接口日志 ID
     */
    @Schema(title = "关联的入站接口日志 ID")

    private UUID apiLogId;
}
