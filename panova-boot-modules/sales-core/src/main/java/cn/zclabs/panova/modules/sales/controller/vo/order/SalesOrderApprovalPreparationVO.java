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

package cn.zclabs.panova.modules.sales.controller.vo.order;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

/**
 * 提交审批弹窗的准备结果，订单摘要和审批路径来自同一次按 WRITE 范围的读取
 *
 * @param document 订单摘要，带组织和部门名称
 * @param preview  按订单当前取值试算的审批路径
 * @author payne.zhuang
 * @since 1.0.0 - 2026-10-31
 */
@Builder
@Schema(title = "提交审批准备", description = "提交审批弹窗显示的订单摘要和审批路径。")
public record SalesOrderApprovalPreparationVO(
    @Schema(title = "订单摘要", description = "与审批路径取自同一次读取。") SalesOrderVO document,
    @Schema(title = "审批路径", description = "按订单当前取值试算。销售订单必须审批，审批不可用或无可用流程时拒绝试算。") Object preview) {
}
