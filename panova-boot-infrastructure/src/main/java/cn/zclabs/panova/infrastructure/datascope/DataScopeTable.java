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

import cn.zclabs.panova.common.enums.WorkspaceType;

import java.lang.annotation.*;

/**
 * 在 DO 上声明数据资源编码、归属属性、授权筛选字段和工作区
 * 仅已登记表追加数据范围条件，租户隔离由独立拦截器处理
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface DataScopeTable {

    /**
     * 角色规则引用的稳定资源编码，启动注册时要求非空且唯一
     *
     * @return {@link String} 资源编码
     */
    String code();

    /**
     * 角色授权页展示名称的国际化键，按 {@code data-resource.<资源编码>} 登记于 {@code i18n/messages*.properties}
     * 启动时校验非空，返回前端前按当前语言翻译
     *
     * @return {@link String} 展示名称的国际化键
     */
    String labelKey();

    /**
     * 资源适用的工作区，默认 {@code ALL}；租户忽略表作为资源时必须显式声明 {@code PLATFORM}
     *
     * @return {@link WorkspaceType} 资源适用范围
     */
    WorkspaceType workspace() default WorkspaceType.ALL;

    /**
     * 允许出现在角色授权筛选中的 DO 属性名，注册时校验其存在且类型可映射为筛选标量
     * 空数组表示不支持授权筛选，不接受数据库列名或其他表的属性
     *
     * @return {@code String[]} 授权筛选属性白名单
     */
    String[] filterFields() default {};

    /**
     * 归属人 Java 属性，注册表会通过 MyBatis-Plus 元数据解析物理列
     *
     * @return {@link String} 归属人属性名，默认为 createdBy
     */
    String ownerProperty() default DataScopeColumn.DEFAULT_OWNER_PROPERTY;

    /**
     * 组织 Java 属性名，除非明确声明不支持，否则必须能映射到物理列
     *
     * @return {@link String} 组织属性名，默认为 orgId
     */
    String orgProperty() default DataScopeColumn.DEFAULT_ORG_PROPERTY;

    /**
     * 部门 Java 属性名，除非明确声明不支持，否则必须能映射到物理列
     *
     * @return {@link String} 部门属性名，默认为 deptId
     */
    String deptProperty() default DataScopeColumn.DEFAULT_DEPT_PROPERTY;

    /**
     * 明确不支持的归属维度，这些维度不解析列名，对应范围类型在授权和编译时不可用
     * 未列出的归属属性必须能在启动时解析，缺失属性不能被当成不受限制
     *
     * @return {@code DataScopeColumn[]} 不支持的归属维度
     */
    DataScopeColumn[] unsupportedColumns() default {};
}
