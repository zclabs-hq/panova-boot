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

package cn.zclabs.panova.modules.sales.infrastructure.persistence.dataobject;

import cn.zclabs.panova.common.entity.HasDept;
import cn.zclabs.panova.common.entity.HasOrg;
import cn.zclabs.panova.infrastructure.datascope.DataScopeTable;
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import com.baomidou.mybatisplus.annotation.FieldFill;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.math.BigDecimal;

/**
 * 销售订单数据对象，映射 sls_order
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Getter
@Setter
@ChangeTracked
@TableName("sls_order")
@DataScopeTable(code = SalesDataResources.ORDER, labelKey = "data-resource.sales.order", filterFields = {"billType"})
public class SalesOrderDO extends BaseDO implements HasOrg, HasDept {

    @Serial
    private static final long serialVersionUID = -8067690089887606613L;

    /**
     * 所属组织 ID
     */
    @TableField(fill = FieldFill.INSERT)
    private Long orgId;

    /**
     * 所属部门 ID
     */
    @TableField(fill = FieldFill.INSERT)
    private Long deptId;

    /**
     * 单据号，由编码规则生成，创建后不更新
     */
    @TableField(value = "bill_no", updateStrategy = FieldStrategy.NEVER)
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
     * 业务状态，只由状态流转方法按来源状态条件修改，编辑不更新
     */
    @TableField(value = "status", updateStrategy = FieldStrategy.NEVER)
    private String status;

    /**
     * 是否曾送审；旧单据为空时也要向审批实现确认，避免把退回的订单当成新草稿
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private Boolean approvalSubmitted;

    /**
     * 租户自定义扩展字段 JSON
     */
    @TableField(value = "ext_fields", jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String extFields;
}
