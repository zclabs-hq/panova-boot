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
 * 筛选字段提交到分页请求的位置
 * <p>
 * {@link #FILTER} 进入筛选表达式并编译为 SQL；{@link #QUERY} 进入分页 POST body 的查询参数
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@ContractEnum(dict = true)
public enum FilterSubmitTarget {

    /**
     * 进入 {@code filter} 表达式，由筛选引擎编译
     */
    FILTER,

    /**
     * 进入分页请求体上的业务查询字段，不进入筛选表达式
     */
    QUERY
}
