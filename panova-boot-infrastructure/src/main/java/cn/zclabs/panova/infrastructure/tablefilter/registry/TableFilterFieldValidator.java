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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;

import java.util.Collection;
import java.util.EnumSet;
import java.util.List;

/**
 * 检查表格字段的操作符范围、布局宽度、选项编码格式和 QUERY 属性声明
 * 不检查字典是否存在、页面权限或 FILTER 字段的实际 SQL 列映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
public final class TableFilterFieldValidator {

    private TableFilterFieldValidator() {
    }

    /**
     * 默认宽度与最大宽度是否越界，或默认宽度超过最大宽度
     *
     * @param layoutSpan    默认宽度
     * @param layoutSpanMax 最大宽度
     * @return {@code boolean} 不合法时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static boolean isInvalidLayoutSpan(int layoutSpan, int layoutSpanMax) {
        return FilterFieldDefinition.isInvalidLayoutSpan(layoutSpan)
            || FilterFieldDefinition.isInvalidLayoutSpan(layoutSpanMax)
            || layoutSpan > layoutSpanMax;
    }

    /**
     * 申请的操作符是否为空，或超出允许集合
     *
     * @param allowed   允许的操作符
     * @param requested 申请使用的操作符
     * @return {@code boolean} 越界时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static boolean operatorsOutOfRange(Collection<FilterOperator> allowed, Collection<FilterOperator> requested) {
        if (ObjectUtils.isEmpty(requested)) {
            return true;
        }
        EnumSet<FilterOperator> allowedSet = ObjectUtils.isEmpty(allowed)
            ? EnumSet.noneOf(FilterOperator.class)
            : EnumSet.copyOf(allowed);
        return requested.stream().anyMatch(operator -> !allowedSet.contains(operator));
    }

    /**
     * 默认操作符是否缺失，或不在已开放集合里
     *
     * @param openOperators   已开放操作符
     * @param defaultOperator 默认操作符
     * @return {@code boolean} 不合法时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static boolean defaultOperatorOutOfRange(List<FilterOperator> openOperators, FilterOperator defaultOperator) {
        return ObjectUtils.isEmpty(openOperators) || !openOperators.contains(defaultOperator);
    }

    /**
     * 布局、操作符、选项形状或 QUERY 属性是否不符合目录约束
     * <p>
     * 供启动登记一次判定，调用前标量类型和提交位置必须已经齐备，否则操作符范围无法计算
     *
     * @param field 已通过声明完整性检查的字段
     * @return {@code boolean} 任一规则不通过时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static boolean isInvalidCatalog(FilterFieldDefinition field) {
        return isInvalidLayoutSpan(field.layoutSpan(), field.layoutSpanMax())
            || operatorsOutOfRange(field.scalarType().operators(), field.operators())
            || defaultOperatorOutOfRange(field.operators(), field.defaultOperator())
            || isInvalidOptionShape(field.optionType(), field.optionKey())
            || queryMissingProperty(field.submitTarget(), field.property());
    }

    /**
     * 检查选项编码是否符合声明，拒绝非空编码中的斜杠和普通空格
     * 只做字符串格式检查，不解析地址，也不验证字典是否存在
     *
     * @param optionType 选项来源
     * @param optionKey  选项编码
     * @return {@code boolean} 形状不合法时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static boolean isInvalidOptionShape(FilterOptionType optionType, String optionKey) {
        FilterOptionType effectiveType = ObjectUtils.getIfNull(optionType, FilterOptionType.NONE);
        if (effectiveType == FilterOptionType.NONE) {
            return StringUtils.isNotBlank(optionKey);
        }
        if (StringUtils.isBlank(optionKey)) {
            return true;
        }
        return optionKey.contains(Chars.SLASH) || optionKey.contains(Chars.SPACE);
    }

    /**
     * QUERY 提交位置是否缺少请求属性
     *
     * @param submitTarget 提交位置
     * @param property     请求属性
     * @return {@code boolean} QUERY 且无属性时为真
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static boolean queryMissingProperty(FilterSubmitTarget submitTarget, String property) {
        return submitTarget == FilterSubmitTarget.QUERY && StringUtils.isBlank(property);
    }
}
