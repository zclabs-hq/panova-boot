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
import cn.zclabs.panova.common.exception.BizException;
import org.apache.commons.lang3.EnumUtils;

/**
 * 销售订单的单据类型，保存在 sls_order.bill_type，值为常量名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@ContractEnum(dict = true)
public enum SalesBillType {

    /**
     * 标准订单
     */
    STANDARD,

    /**
     * 样品单
     */
    SAMPLE,

    /**
     * 售后单
     */
    AFTER_SALE;

    /**
     * 校验单据类型编码，编码须与枚举常量名一致
     *
     * @param billType 单据类型编码
     * @throws BizException 编码为空或不对应任何枚举常量时
     * @author payne.zhuang
     * @since 1.0.0 - 2026-09-05
     */
    public static void requireValid(String billType) {
        if (!EnumUtils.isValidEnum(SalesBillType.class, billType)) {
            throw BizException.i18n("sales.order.bill-type.invalid");
        }
    }
}
