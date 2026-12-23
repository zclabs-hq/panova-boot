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

package cn.zclabs.panova.common.enums;

/**
 * 角色、岗位规则的范围限定；参照的组织基准由规则的 {@code rangeBase} 指定；不限时规则不填范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@ContractEnum(dict = true)
public enum ReceiverRange {

    /**
     * 与基准同组织
     */
    SAME_ORG,

    /**
     * 基准组织及下级组织
     */
    SAME_ORG_AND_CHILD,

    /**
     * 与基准同部门
     */
    SAME_DEPT,

    /**
     * 基准部门及下级部门
     */
    SAME_DEPT_AND_CHILD;

    /**
     * 范围参照取单据所属组织或部门时的取值，其他取值为人员基准编码
     */
    public static final String BASE_DOCUMENT = "DOCUMENT";

    /**
     * 是否按组织限定
     *
     * @return {@code boolean} true 表示参照组织，false 表示参照部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean byOrg() {
        return this == SAME_ORG || this == SAME_ORG_AND_CHILD;
    }

    /**
     * 是否包含下级
     *
     * @return {@code boolean} true 表示包含下级组织或部门
     * @author payne.zhuang
     * @since 1.0.0 - 2026-04-11
     */
    public boolean includeChildren() {
        return this == SAME_ORG_AND_CHILD || this == SAME_DEPT_AND_CHILD;
    }
}
