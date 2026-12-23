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
 * 提供筛选编译所需的规则、排序、多值和嵌套深度上限
 * 未装配时使用 {@link TableFilterLimits#defaults()}，读取异常向上传播
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@FunctionalInterface
public interface TableFilterLimitProvider {

    /**
     * 读取当前编译应使用的上限，调用方不捕获读取异常，原样向上抛出
     *
     * @return {@link TableFilterLimits} 当前上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    TableFilterLimits currentLimits();
}
