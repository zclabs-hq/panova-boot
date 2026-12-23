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

package cn.zclabs.panova.infrastructure.tablefilter.compile;

/**
 * 筛选编译时用的条数和层数上限
 * <p>
 * 业务模块可通过 {@link TableFilterLimitProvider} 提供生效值；此记录不校验数值是否为正
 *
 * @param maxDepth       筛选分组允许的最大嵌套层数
 * @param maxRules       单次查询允许的最大规则数量
 * @param maxSorts       单次查询允许的最大排序字段数
 * @param maxMultiValues 单条多值规则允许的最大值数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
public record TableFilterLimits(int maxDepth, int maxRules, int maxSorts, int maxMultiValues) {

    /**
     * 返回代码内置的上限，未装配上限提供者时直接使用，系统设置 {@code system.table_filter} 的默认值也取自这里；
     * 读取设置出错时不回退到此值
     *
     * @return {@link TableFilterLimits} 代码内置上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static TableFilterLimits defaults() {
        return new TableFilterLimits(5, 50, 10, 100);
    }
}
