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

package cn.zclabs.panova.infrastructure.datascope;

import lombok.Getter;

/**
 * 结构范围依赖的归属维度及默认 Java 属性名
 * <p>
 * 默认属性由资源注解使用，注册表再通过 MyBatis 映射读取物理列名
 * 枚举保存的是属性名，不直接约定数据库列名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
public enum DataScopeColumn {

    /**
     * 归属人列，默认属性是 {@code createdBy}
     */
    OWNER(DataScopeColumn.DEFAULT_OWNER_PROPERTY),

    /**
     * 组织列，默认属性是 {@code orgId}
     */
    ORG(DataScopeColumn.DEFAULT_ORG_PROPERTY),

    /**
     * 部门列，默认属性是 {@code deptId}
     */
    DEPT(DataScopeColumn.DEFAULT_DEPT_PROPERTY);

    /**
     * 归属人列的默认 Java 属性
     */
    public static final String DEFAULT_OWNER_PROPERTY = "createdBy";

    /**
     * 组织列的默认 Java 属性
     */
    public static final String DEFAULT_ORG_PROPERTY = "orgId";

    /**
     * 部门列的默认 Java 属性
     */
    public static final String DEFAULT_DEPT_PROPERTY = "deptId";

    /**
     * 该归属维度的默认 Java 属性名，可由资源注解覆盖
     */
    private final String defaultProperty;

    /**
     * 登记数据权限列的默认实体属性名
     *
     * @param defaultProperty 没有显式指定属性时使用的名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    DataScopeColumn(String defaultProperty) {
        this.defaultProperty = defaultProperty;
    }
}
