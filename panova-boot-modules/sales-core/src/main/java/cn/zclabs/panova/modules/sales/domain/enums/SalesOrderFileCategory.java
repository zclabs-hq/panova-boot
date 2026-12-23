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

package cn.zclabs.panova.modules.sales.domain.enums;

import cn.zclabs.panova.modules.system.api.file.spi.FileCategory;

/**
 * 销售订单的附件类型，声明顺序即上传时的选项顺序；显示名称见 file.category.sales.order.* 词条
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
public enum SalesOrderFileCategory implements FileCategory {

    /**
     * 合同
     */
    CONTRACT,

    /**
     * 报价单
     */
    QUOTATION,

    /**
     * 签收单
     */
    DELIVERY_RECEIPT,

    /**
     * 导入数据，解析由业务另行实现
     */
    IMPORT_DATA,

    /**
     * 其他
     */
    OTHER
}
