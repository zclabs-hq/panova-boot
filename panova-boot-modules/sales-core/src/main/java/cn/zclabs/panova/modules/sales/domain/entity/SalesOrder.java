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

package cn.zclabs.panova.modules.sales.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.modules.sales.api.enums.SalesOrderStatus;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.math.BigDecimal;
import java.util.Map;

/**
 * 销售订单领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SalesOrder extends BaseEntity {

    @Serial
    private static final long serialVersionUID = -7930174578483289277L;

    /**
     * 所属组织 ID
     */
    private Long orgId;

    /**
     * 所属部门 ID
     */
    private Long deptId;

    /**
     * 单据号，租户内唯一
     */
    private String billNo;

    /**
     * 单据类型
     */
    private String billType;

    /**
     * 金额
     */
    private BigDecimal amount;

    /**
     * 备注
     */
    private String remark;

    /**
     * 业务状态，由提交审批和审批结果修改
     */
    private SalesOrderStatus status;

    /**
     * 是否曾送审；旧单据为空时也要向审批实现确认，避免把退回的订单当成新草稿
     */
    private Boolean approvalSubmitted;

    /**
     * 租户自定义扩展字段键值对
     */
    private Map<String, Object> extFields;

    /**
     * 检查订单处于草稿或已拒绝，只有这两种状态可以编辑、删除和提交
     *
     * @throws BizException 订单已提交审批或已审核时抛出
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-05
     */
    public void assertEditable() {
        if (!SalesOrderStatus.EDITABLE.contains(status)) {
            throw BizException.i18n("sales.order.status.locked");
        }
    }
}
