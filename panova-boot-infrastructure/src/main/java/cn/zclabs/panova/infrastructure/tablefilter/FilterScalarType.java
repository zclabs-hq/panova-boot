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

package cn.zclabs.panova.infrastructure.tablefilter;

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterValueKind;
import lombok.Getter;

import java.util.List;

/**
 * 服务端参数绑定前使用的标量类型
 * <p>
 * 属于服务端内部的类型推断实现，不进入公共请求协议；
 * 客户端编辑类型统一使用 {@link FilterValueKind}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public enum FilterScalarType {
    /**
     * 文本
     */
    TEXT(FilterValueKind.TEXT, OperatorProfile.TEXT),

    /**
     * UUID 作为文本输入，只允许标识比较，不开放模糊匹配
     */
    UUID(FilterValueKind.TEXT, OperatorProfile.IDENTIFIER),

    /**
     * 整数
     */
    INTEGER(FilterValueKind.NUMBER, OperatorProfile.COMPARABLE),

    /**
     * 长整数
     */
    LONG(FilterValueKind.NUMBER, OperatorProfile.COMPARABLE),

    /**
     * 小数
     */
    DECIMAL(FilterValueKind.NUMBER, OperatorProfile.COMPARABLE),

    /**
     * 布尔值
     */
    BOOLEAN(FilterValueKind.BOOLEAN, OperatorProfile.BOOLEAN),

    /**
     * 日期
     */
    DATE(FilterValueKind.DATE, OperatorProfile.COMPARABLE),

    /**
     * 日期时间
     */
    DATETIME(FilterValueKind.DATETIME, OperatorProfile.COMPARABLE);

    /**
     * 无选项来源时对应的客户端编辑类型
     */
    @Getter
    private final FilterValueKind defaultValueKind;

    /**
     * 操作符能力分组
     */
    private final OperatorProfile operatorProfile;

    /**
     * 绑定字段的默认编辑类型和允许操作符集合
     *
     * @param defaultValueKind 无字典来源时的客户端编辑类型
     * @param operatorProfile  与标量类型匹配的操作符配置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    FilterScalarType(FilterValueKind defaultValueKind, OperatorProfile operatorProfile) {
        this.defaultValueKind = defaultValueKind;
        this.operatorProfile = operatorProfile;
    }

    /**
     * 新字段首次配置统一使用等于，其他操作符由字段配置开放
     *
     * @return {@link FilterOperator} 默认操作符
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterOperator defaultOperator() {
        return FilterOperator.EQ;
    }

    /**
     * 返回该标量类型允许配置的最大操作符集合
     *
     * @return {@link List} 最大操作符集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public List<FilterOperator> operators() {
        return operatorProfile.operators;
    }

    /**
     * 标量类型共享的操作符能力分组
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    private enum OperatorProfile {
        /**
         * 文本匹配能力
         */
        TEXT(FilterOperator.EQ, FilterOperator.NE, FilterOperator.CONTAINS,
            FilterOperator.NOT_CONTAINS, FilterOperator.STARTS_WITH, FilterOperator.ENDS_WITH, FilterOperator.IN,
            FilterOperator.NOT_IN, FilterOperator.IS_EMPTY, FilterOperator.IS_NOT_EMPTY),

        /**
         * 标识符只支持相等、集合与空值判断
         */
        IDENTIFIER(FilterOperator.EQ, FilterOperator.NE, FilterOperator.IN,
            FilterOperator.NOT_IN, FilterOperator.IS_NULL, FilterOperator.IS_NOT_NULL),

        /**
         * 数字与日期比较能力
         */
        COMPARABLE(FilterOperator.EQ, FilterOperator.NE, FilterOperator.GT,
            FilterOperator.GTE, FilterOperator.LT, FilterOperator.LTE, FilterOperator.BETWEEN,
            FilterOperator.NOT_BETWEEN, FilterOperator.IN, FilterOperator.NOT_IN, FilterOperator.IS_NULL,
            FilterOperator.IS_NOT_NULL),

        /**
         * 布尔判断能力
         */
        BOOLEAN(FilterOperator.EQ, FilterOperator.NE);

        /**
         * 该字段类型允许使用的筛选操作符
         */
        private final List<FilterOperator> operators;

        /**
         * 保存操作符的不可变有序列表
         *
         * @param operators 该类型允许的操作符，顺序用于默认展示
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-06
         */
        OperatorProfile(FilterOperator... operators) {
            this.operators = List.of(operators);
        }
    }
}
