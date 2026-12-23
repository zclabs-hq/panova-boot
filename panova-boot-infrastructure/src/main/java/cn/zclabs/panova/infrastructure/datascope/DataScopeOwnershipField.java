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

import cn.zclabs.panova.common.enums.DataScopeType;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.datascope.registry.DataResourceMetadata;
import lombok.Getter;
import org.jetbrains.annotations.PropertyKey;

import java.util.Arrays;
import java.util.List;
import java.util.Optional;

/**
 * 授权筛选默认提供的归属字段，每个字段的取值是作用在同一归属列上的结构范围类型
 * <p>
 * 生成的条件和角色直接选择该范围类型时一致，由数据范围编译器统一生成；要指定具体的组织、部门或用户，使用对应的自定义范围类型
 * 字段标识即枚举名，业务白名单使用驼峰属性名，两者不会重名
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
public enum DataScopeOwnershipField {

    /**
     * 归属人
     */
    OWNER("data-scope.filter.field.owner", List.of(DataScopeType.SELF)),

    /**
     * 所属组织
     */
    ORG("data-scope.filter.field.org",
        List.of(DataScopeType.ORG, DataScopeType.ORG_AND_CHILD, DataScopeType.CHILD_ORG)),

    /**
     * 所属部门
     */
    DEPT("data-scope.filter.field.dept",
        List.of(DataScopeType.DEPT, DataScopeType.DEPT_AND_CHILD, DataScopeType.MANAGED_DEPT_AND_CHILD));

    /**
     * 归属字段允许的操作符，不等于表示排除该范围内的记录
     */
    public static final List<FilterOperator> OPERATORS = List.of(FilterOperator.EQ, FilterOperator.NE);

    /**
     * 字段名称的国际化键
     */
    private final String labelKey;

    /**
     * 该字段可选的范围类型
     */
    private final List<DataScopeType> scopeTypes;

    /**
     * 登记字段名称和可选范围类型
     *
     * @param labelKey   字段名称的国际化键
     * @param scopeTypes 该字段可选的范围类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    DataScopeOwnershipField(@PropertyKey(resourceBundle = "i18n.messages") String labelKey, List<DataScopeType> scopeTypes) {
        this.labelKey = labelKey;
        this.scopeTypes = scopeTypes;
    }

    /**
     * 按规则值匹配该字段的范围类型，只接受与枚举名完全一致的字符串
     *
     * @param value 规则中保存的值
     * @return {@link Optional} 匹配到的范围类型；类型不对或不属于该字段时为空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public Optional<DataScopeType> scopeTypeOf(Object value) {
        if (!(value instanceof String name)) {
            return Optional.empty();
        }
        return scopeTypes.stream().filter(type -> type.name().equals(name)).findFirst();
    }

    /**
     * 列出资源支持的归属字段，顺序与枚举声明一致
     * <p>
     * 和角色选择范围类型时一样，用 {@link DataResourceMetadata#doesNotSupport} 判断；
     * 在 {@code @DataScopeTable} 的 unsupportedColumns 中声明不支持的维度，注册时不会解析物理列，对应字段也就不开放
     * 例如文件表不支持组织和部门，只开放归属人；任务调度的三张表三项都不支持，没有归属字段
     *
     * @param resource 数据资源
     * @return {@link List} 可用的归属字段，资源为空时为空列表
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static List<DataScopeOwnershipField> supportedBy(DataResourceMetadata resource) {
        if (resource == null) {
            return List.of();
        }
        return Arrays.stream(values()).filter(field -> field.isSupportedBy(resource)).toList();
    }

    /**
     * 判断资源是否支持该字段的全部范围类型，同一字段的范围类型比较的都是同一个归属列
     *
     * @param resource 数据资源
     * @return {@code boolean} 资源登记了对应归属列时为 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    private boolean isSupportedBy(DataResourceMetadata resource) {
        return scopeTypes.stream().noneMatch(resource::doesNotSupport);
    }

    /**
     * 按字段标识匹配归属字段
     *
     * @param fieldKey 规则中的字段标识
     * @return {@link Optional} 匹配到的归属字段，业务字段返回空
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-21
     */
    public static Optional<DataScopeOwnershipField> find(String fieldKey) {
        return Arrays.stream(values()).filter(field -> field.name().equals(fieldKey)).findFirst();
    }
}
