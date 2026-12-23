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
 * 筛选字段默认值的动态取值方式，保存在默认值对象的 mode 中
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@ContractEnum
public enum FilterDefaultValueMode {

    /**
     * 相对今天回溯若干天的日期区间，天数保存在 days 中
     */
    RELATIVE_DAYS
}
