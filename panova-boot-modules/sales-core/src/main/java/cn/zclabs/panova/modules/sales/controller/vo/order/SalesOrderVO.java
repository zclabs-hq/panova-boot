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

import cn.zclabs.panova.common.core.BaseVO;
import cn.zclabs.panova.common.util.JsonUtils;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldPermissionResource;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtected;
import cn.zclabs.panova.infrastructure.fieldpermission.FieldProtectedExtFields;
import cn.zclabs.panova.modules.sales.domain.constants.SalesDataResources;
import cn.zclabs.panova.modules.sales.domain.constants.SalesTableKeys;
import cn.zclabs.panova.modules.system.api.exports.spi.ExportColumn;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;
import tools.jackson.databind.annotation.JsonSerialize;

import java.io.Serial;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Map;

/**
 * 销售订单响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
@FieldPermissionResource(resourceCode = SalesDataResources.ORDER, labelKey = "data-resource.sales.order", tableKey = SalesTableKeys.ORDER)
@Schema(title = "销售订单", description = "销售订单头表信息。")
public class SalesOrderVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = 4531900587446816830L;

    /**
     * 所属组织 ID
     */
    @Schema(title = "组织 ID", description = "用于标识所属组织的唯一编号。")
    private Long orgId;

    /**
     * 组织名称
     */
    @ExportColumn(label = "sales.order.export.orgName")
    @Schema(title = "组织名称", description = "所属组织的展示名称。")
    private String orgName;

    /**
     * 所属部门 ID
     */
    @Schema(title = "部门 ID", description = "用于标识所属部门的唯一编号。")
    private Long deptId;

    /**
     * 部门名称
     */
    @ExportColumn(label = "sales.order.export.deptName")
    @Schema(title = "部门名称", description = "所属部门的展示名称。")
    private String deptName;

    /**
     * 单据号
     */
    @ExportColumn(label = "sales.order.export.billNo")
    @Schema(title = "单据号", description = "租户内唯一。")
    private String billNo;

    /**
     * 单据类型
     */
    @FieldProtected(labelKey = "sales.order.export.billType", required = true)
    @ExportColumn(dict = "sales_bill_type", label = "sales.order.export.billType")
    @Schema(title = "单据类型", description = "STANDARD / SAMPLE / AFTER_SALE。")
    private String billType;

    /**
     * 金额
     */
    @FieldProtected(labelKey = "sales.order.export.amount", required = true)
    @ExportColumn(label = "sales.order.export.amount")
    @Schema(title = "金额", description = "订单金额。")
    private BigDecimal amount;

    /**
     * 备注
     */
    @FieldProtected(labelKey = "sales.order.export.remark")
    @ExportColumn(label = "sales.order.export.remark")
    @Schema(title = "备注", description = "补充说明。")
    private String remark;

    /**
     * 业务状态
     */
    @ExportColumn(dict = "sales_order_status", label = "sales.order.export.status")
    @Schema(title = "业务状态", description = "DRAFT 草稿 / PENDING 待审核 / APPROVED 已审核 / REJECTED 已拒绝；草稿和已拒绝可编辑、删除和提交")
    private String status;

    /**
     * 租户自定义扩展字段键值对
     */
    @FieldProtectedExtFields
    @ExportColumn(label = "sales.order.export.extFields")
    @Schema(title = "扩展字段", description = "租户自定义字段键值对，小数和大整数以字符串返回以保留精度。")
    @JsonSerialize(contentConverter = JsonUtils.BigNumberToString.class)
    private Map<String, Object> extFields;

    /**
     * 创建时间，继承自 {@link BaseVO}，在这里声明为导出字段
     *
     * @return {@link Instant} 创建时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-26
     */
    @Override
    @ExportColumn(label = "sales.order.export.createdAt")
    public Instant getCreatedAt() {
        return super.getCreatedAt();
    }
}
