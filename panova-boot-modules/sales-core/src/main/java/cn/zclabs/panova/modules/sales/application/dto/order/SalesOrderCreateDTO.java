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

import cn.zclabs.panova.common.constants.AmountLimits;
import cn.zclabs.panova.common.util.JsonUtils;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import tools.jackson.databind.annotation.JsonDeserialize;

import java.io.Serial;
import java.io.Serializable;
import java.math.BigDecimal;
import java.util.Map;

/**
 * 销售订单创建请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */

@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Schema(title = "销售订单创建请求", description = "用于提交销售订单的创建信息。")
public class SalesOrderCreateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6507549553423025106L;

    /**
     * 所属组织 ID
     */
    @NotNull(message = "{sales.order.validation.org.required}")
    @Schema(title = "组织 ID", description = "用于标识所属组织的唯一编号。", example = "1")
    private Long orgId;

    /**
     * 所属部门 ID
     */
    @NotNull(message = "{sales.order.validation.dept.required}")
    @Schema(title = "部门 ID", description = "用于标识所属部门的唯一编号。", example = "1")
    private Long deptId;

    /**
     * 单据类型
     */
    @NotBlank(message = "{sales.order.validation.type.required}")
    @Schema(title = "单据类型", description = "STANDARD / SAMPLE / AFTER_SALE。", example = "STANDARD")
    private String billType;

    /**
     * 金额（NUMERIC(18,2)）
     */
    @NotNull(message = "{sales.order.validation.amount.required}")
    @DecimalMin(value = "0", message = "{sales.order.validation.amount.min}")
    @Digits(integer = AmountLimits.INTEGER_DIGITS, fraction = AmountLimits.SCALE,
        message = "{sales.order.validation.amount.digits}")
    @Schema(title = "金额", description = "订单金额，对应 NUMERIC(18,2)。", example = "1000.00")
    private BigDecimal amount;

    /**
     * 备注
     */
    @Schema(title = "备注", description = "补充说明。")
    private String remark;

    /**
     * 租户自定义扩展字段键值对
     */
    @Schema(title = "扩展字段", description = "租户自定义字段键值对。")
    @JsonDeserialize(using = JsonUtils.ExactDecimalMapDeserializer.class)
    private Map<String, Object> extFields;
}
