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
 * 编码规则的变量编码，内置变量和业务变量都在此登记
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
public final class CodeVariables {

    /**
     * 内置变量，当前组织编码
     */
    public static final String ORG_CODE = "orgCode";

    /**
     * 内置变量，当前部门编码
     */
    public static final String DEPT_CODE = "deptCode";

    /**
     * 内置变量，当前租户编码
     */
    public static final String TENANT_CODE = "tenantCode";

    /**
     * 业务变量，单据类型
     */
    public static final String BILL_TYPE = "billType";

    private CodeVariables() {
    }
}
