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

package cn.zclabs.panova.modules.sales.domain.constants;

import cn.zclabs.panova.modules.sales.domain.enums.SalesOrderFileCategory;
import cn.zclabs.panova.modules.system.api.enums.FileBusinessSource;
import cn.zclabs.panova.modules.system.api.file.spi.FileBusinessType;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 销售模块的附件类型，调用文件接口时用 {@code sysFileApi.module(SalesFileTypes.ORDER)} 指定类型
 * 新增类型先在 {@link FileBusinessSource} 增加常量
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-09-05
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class SalesFileTypes {

    /**
     * 销售订单附件，业务 ID 对应 {@code sls_order.id}；订单删除后附件保留，附件类型见 {@link SalesOrderFileCategory}
     */
    public static final FileBusinessType ORDER = FileBusinessType
        .of(FileBusinessSource.SALES_ORDER)
        .withCategories(SalesOrderFileCategory.class);
}
