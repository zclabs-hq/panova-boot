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

import cn.zclabs.panova.common.core.PageQuery;
import cn.zclabs.panova.common.enums.OperationType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;
import java.util.List;

/**
 * 单据操作记录查询，能否读取单据由单据所在模块的 {@code BizAccessProvider} 判断
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@Getter
@Setter
@Schema(title = "单据操作记录查询", description = "按单据 ID 分页查询操作记录。")
public class LogOperationHistoryQueryDTO extends PageQuery {

    @Serial
    private static final long serialVersionUID = 7385520744559086163L;

    /**
     * 单据 ID
     */
    @NotNull(message = "{log.query.biz.required}")
    @Schema(title = "单据 ID", description = "要查看操作记录的单据。")
    private Long bizId;

    /**
     * 操作类型，为空时不限；直接修改按变更类型对应到创建、修改、删除
     */
    @Schema(title = "操作类型", description = "为空时不限。")
    private List<OperationType> operationTypes;

    /**
     * 记录时间范围，左闭右开；为空时默认最近 90 天
     */
    @Schema(title = "记录时间范围", description = "左闭右开，为空时默认最近 90 天。")
    private List<Instant> recordedAt;
}
