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

package cn.zclabs.panova.modules.log.application.dto.history;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.UUID;

/**
 * 查询触发单据某条操作的接口请求，能否读取单据由单据所在模块的 {@code BizAccessProvider} 判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Schema(title = "单据操作的接口请求查询", description = "按单据 ID 和操作 ID 读取触发该操作的接口请求。")
public class LogOperationRequestQueryDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = -4344361053524491195L;

    /**
     * 单据 ID
     */
    @NotNull(message = "{log.query.biz.required}")
    @Schema(title = "单据 ID", description = "操作所属的单据。")
    private Long bizId;

    /**
     * 操作 ID，取自操作记录
     */
    @NotNull(message = "{log.query.id.required}")
    @Schema(title = "操作 ID", description = "取自操作记录的 id；未经系统的直接修改没有接口请求。")
    private UUID operationId;
}
