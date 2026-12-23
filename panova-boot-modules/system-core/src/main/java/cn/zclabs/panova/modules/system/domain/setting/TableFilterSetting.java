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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.infrastructure.tablefilter.compile.TableFilterLimits;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

/**
 * 高级筛选策略，对应 {@code system.table_filter}
 * <p>
 * 管一张表能存多少视图，以及一次查询能带多少规则、嵌套、排序和多选值
 *
 * @param maxViewsPerTable 单个用户在同一访问范围和表格下允许保存的视图数量
 * @param maxRules         单次查询允许的最大规则数量
 * @param maxDepth         筛选分组允许的最大嵌套层数
 * @param maxSorts         单次查询允许的最大排序字段数
 * @param maxMultiValues   单条多值规则允许的最大值数量
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public record TableFilterSetting(
    @Min(1) @Max(200) int maxViewsPerTable,
    @Min(1) @Max(200) int maxRules,
    @Min(1) @Max(10) int maxDepth,
    @Min(1) @Max(20) int maxSorts,
    @Min(1) @Max(500) int maxMultiValues) {

    /**
     * 设置组标识
     */
    public static final String SETTING_KEY = "system.table_filter";

    /**
     * 代码内置策略，规则数、嵌套层数、排序数和多选值数量的上限与 {@link TableFilterLimits#defaults()} 一致
     *
     * @return {@link TableFilterSetting} 默认高级筛选策略
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static TableFilterSetting defaultSetting() {
        TableFilterLimits d = TableFilterLimits.defaults();
        return new TableFilterSetting(50, d.maxRules(), d.maxDepth(), d.maxSorts(), d.maxMultiValues());
    }
}
