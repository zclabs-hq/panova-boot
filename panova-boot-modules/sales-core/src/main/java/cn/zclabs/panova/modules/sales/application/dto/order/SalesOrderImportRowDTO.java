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
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.apache.fesod.sheet.annotation.ExcelProperty;

import java.math.BigDecimal;

/**
 * 导入订单时工作表的一行，列名与导入模板的表头逐列对应
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-19
 */
@Getter
@Setter
@NoArgsConstructor
public class SalesOrderImportRowDTO {

    /**
     * 单据类型，填 STANDARD、SAMPLE 或 AFTER_SALE
     */
    @NotBlank(message = "{sales.order.validation.type.required}")
    @ExcelProperty("单据类型")
    private String billType;

    /**
     * 金额
     */
    @NotNull(message = "{sales.order.validation.amount.required}")
    @DecimalMin(value = "0", message = "{sales.order.validation.amount.min}")
    @Digits(integer = AmountLimits.INTEGER_DIGITS, fraction = AmountLimits.SCALE, message = "{sales.order.validation.amount.digits}")
    @ExcelProperty("金额")
    private BigDecimal amount;

    /**
     * 备注，可留空
     */
    @ExcelProperty("备注")
    private String remark;
}
