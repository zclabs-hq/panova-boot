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

package cn.zclabs.panova.common.filter;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 高级筛选支持的操作符
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@ContractEnum(dict = true)
public enum FilterOperator {
    /**
     * 等于
     */
    EQ,

    /**
     * 不等于
     */
    NE,

    /**
     * 包含文本
     */
    CONTAINS,

    /**
     * 不包含文本
     */
    NOT_CONTAINS,

    /**
     * 以指定文本开头
     */
    STARTS_WITH,

    /**
     * 以指定文本结尾
     */
    ENDS_WITH,

    /**
     * 大于
     */
    GT,

    /**
     * 大于或等于
     */
    GTE,

    /**
     * 小于
     */
    LT,

    /**
     * 小于或等于
     */
    LTE,

    /**
     * 位于闭区间内
     */
    BETWEEN,

    /**
     * 位于闭区间外
     */
    NOT_BETWEEN,

    /**
     * 匹配集合中的任一值
     */
    IN,

    /**
     * 不匹配集合中的任何值
     */
    NOT_IN,

    /**
     * 为 null 或空文本
     */
    IS_EMPTY,

    /**
     * 非 null 且非空文本
     */
    IS_NOT_EMPTY,

    /**
     * 为 null
     */
    IS_NULL,

    /**
     * 非 null
     */
    IS_NOT_NULL;

    /**
     * 操作符需要的值结构；保存视图和查询编译共用，避免各处自己判断空值、多值和区间
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public enum ValueShape {
        /**
         * 规则本身就是条件，不接收筛选值
         */
        NONE,

        /**
         * 单个比较值
         */
        SCALAR,

        /**
         * 多个候选值，空数组视为未填写
         */
        MULTIPLE,

        /**
         * 起止区间，缺一端不能提交
         */
        RANGE
    }

    /**
     * 返回当前操作符需要的值结构
     *
     * @return {@link ValueShape} 值结构
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public ValueShape valueShape() {
        return switch (this) {
            case IS_EMPTY, IS_NOT_EMPTY, IS_NULL, IS_NOT_NULL -> ValueShape.NONE;
            case IN, NOT_IN -> ValueShape.MULTIPLE;
            case BETWEEN, NOT_BETWEEN -> ValueShape.RANGE;
            default -> ValueShape.SCALAR;
        };
    }

    /**
     * 判断当前操作符是否需要填写筛选值
     *
     * @return {@code boolean} 需要填写值时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public boolean requiresValue() {
        return valueShape() != ValueShape.NONE;
    }
}
