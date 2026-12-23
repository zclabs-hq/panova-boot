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

import org.apache.commons.lang3.EnumUtils;

import java.util.Set;

/**
 * 角色在一个菜单上的结构范围类型
 * <p>
 * 运行时遇到未知或空值时按 {@link #NONE} 处理；保存新配置时仍会拒绝未知值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@ContractEnum(dict = true)
public enum DataScopeType {

    /**
     * 不可见任何数据（未配置或未知类型的回退值）
     */
    NONE,

    /**
     * 当前租户全部数据
     */
    ALL,

    /**
     * 本组织，用户所属的全部组织，不只是主组织
     */
    ORG,

    /**
     * 本组织及下级，用户所属的每个组织及其各层下级组织
     */
    ORG_AND_CHILD,

    /**
     * 仅下级组织，用户所属各组织的各层下级，所属组织本身不计入
     */
    CHILD_ORG,

    /**
     * 本部门，用户所属的全部部门，不只是主部门
     */
    DEPT,

    /**
     * 本部门及下级，用户所属的每个部门及其各层下级部门
     */
    DEPT_AND_CHILD,

    /**
     * 负责部门及下级
     */
    MANAGED_DEPT_AND_CHILD,

    /**
     * 仅本人创建/归属的数据
     */
    SELF,

    /**
     * 本人的数据，以及所属各组织的各层下级组织中的数据，所属组织本身不计入
     */
    SELF_AND_CHILD_ORG,

    /**
     * 指定组织及下级
     */
    CUSTOM_ORG,

    /**
     * 指定部门及下级
     */
    CUSTOM_DEPT,

    /**
     * 指定用户
     */
    CUSTOM_USER,

    /**
     * 按授权筛选条件限定的数据（以当前租户全部数据为基础做条件过滤）
     */
    CUSTOM_FILTER;

    /**
     * 允许在结构范围上继续追加角色授权筛选的类型
     */
    private static final Set<DataScopeType> STRUCTURAL_TYPES = Set.of(
        ORG,
        ORG_AND_CHILD,
        CHILD_ORG,
        DEPT,
        DEPT_AND_CHILD,
        MANAGED_DEPT_AND_CHILD,
        SELF,
        SELF_AND_CHILD_ORG
    );

    /**
     * 按存储码解析，不匹配的值返回 {@link #NONE}，避免运行时把未知类型当成全部行
     *
     * @param code 存储码
     * @return {@link DataScopeType} 范围类型，空或未知时为 {@link #NONE}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static DataScopeType fromCode(String code) {
        return EnumUtils.getEnum(DataScopeType.class, code, NONE);
    }

    /**
     * 判断存储码是否为空或不对应任何数据范围类型
     *
     * @param code 待检查的存储码
     * @return {@code boolean} 存储码为空或未知时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static boolean isUnknownCode(String code) {
        return !EnumUtils.isValidEnum(DataScopeType.class, code);
    }

    /**
     * 判断该类型是否需要自定义 ID 列表
     *
     * @return {@code boolean} 需要 {@code data_scope_ids} 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean requiresCustomIds() {
        return this == CUSTOM_ORG || this == CUSTOM_DEPT || this == CUSTOM_USER;
    }

    /**
     * 判断单独选该类型时是否必须带筛选表达式
     *
     * @return {@code boolean} {@link #CUSTOM_FILTER} 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean requiresFilter() {
        return this == CUSTOM_FILTER;
    }

    /**
     * 判断是否为可按当前用户组织、部门或本人身份解析的结构范围
     *
     * @return {@code boolean} 结构范围类型时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean isStructural() {
        return STRUCTURAL_TYPES.contains(this);
    }

    /**
     * 判断该类型是否允许附加筛选条件，结构范围可以收窄结果，{@link #CUSTOM_FILTER} 必须使用筛选条件
     *
     * @return {@code boolean} 允许附加筛选条件时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public boolean allowsFilter() {
        return isStructural() || requiresFilter();
    }
}
