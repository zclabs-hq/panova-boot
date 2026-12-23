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

package cn.zclabs.panova.modules.sales.application.dto.order;

import cn.zclabs.panova.common.core.FilterPageQuery;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.time.Instant;
import java.util.List;

/**
 * 销售订单分页查询请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Getter
@Setter
@Schema(title = "销售订单分页查询请求", description = "用于按条件分页查询销售订单。")
public class SalesOrderQueryDTO extends FilterPageQuery {

    @Serial
    private static final long serialVersionUID = -680226235901726612L;

    /**
     * 单据号
     */
    @Schema(title = "单据号", description = "按单据号筛选。", example = "SO-HQ-001")
    private String billNo;

    /**
     * 单据类型
     */
    @Schema(title = "单据类型", description = "STANDARD / SAMPLE / AFTER_SALE。", example = "STANDARD")
    private String billType;

    /**
     * 组织 ID
     */
    @Schema(title = "组织", description = "用于标识组织的唯一编号。", example = "1")
    private Long orgId;

    /**
     * 部门 ID
     */
    @Schema(title = "部门", description = "用于标识部门的唯一编号。", example = "1")
    private Long deptId;

    /**
     * 按 created_at 过滤的半开时间范围，[开始, 结束)
     */
    @Schema(title = "创建时间", description = "[开始, 结束)，按订单创建时间筛选，最多两项。")
    private List<Instant> createdAt;

    /**
     * 按 updated_at 过滤的半开时间范围，[开始, 结束)
     */
    @Schema(title = "更新时间", description = "[开始, 结束)，按订单更新时间筛选，最多两项。")
    private List<Instant> updatedAt;
}
