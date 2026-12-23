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

package cn.zclabs.panova.modules.sales.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

import java.util.Set;

/**
 * 销售订单的业务状态；草稿和已拒绝可以编辑、删除和提交，待审核和已审核只读
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@ContractEnum(dict = true)
public enum SalesOrderStatus {

    /**
     * 草稿，包括被退回到发起人和被撤销的订单
     */
    DRAFT,

    /**
     * 待审核，审批中
     */
    PENDING,

    /**
     * 已审核
     */
    APPROVED,

    /**
     * 已拒绝，审批被拒绝或终止
     */
    REJECTED;

    /**
     * 可以编辑、删除和提交的状态
     */
    public static final Set<SalesOrderStatus> EDITABLE = Set.of(DRAFT, REJECTED);

    /**
     * 等待审批结果的状态，结果更新只处理该状态
     */
    public static final Set<SalesOrderStatus> IN_APPROVAL = Set.of(PENDING);
}
