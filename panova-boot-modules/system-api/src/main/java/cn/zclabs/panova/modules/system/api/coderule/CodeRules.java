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

package cn.zclabs.panova.modules.system.api.coderule;

/**
 * 编码规则的规则编码，代码中取号的规则在此登记
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public final class CodeRules {

    /**
     * 销售订单号
     */
    public static final String SALES_ORDER = "sales.order";

    /**
     * 公告文号
     */
    public static final String SYSTEM_ANNOUNCEMENT = "system.announcement";

    /**
     * 租户编码
     */
    public static final String SYSTEM_TENANT = "system.tenant";

    private CodeRules() {
    }
}
