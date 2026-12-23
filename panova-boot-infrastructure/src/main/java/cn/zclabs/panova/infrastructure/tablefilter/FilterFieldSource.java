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

/**
 * 可筛选字段来源
 * <p>
 * {@link #RESULT_FIELD} 表示常规表格字段，{@link #FILTER_ONLY} 表示仅用于查询的字段
 * 来源用于描述字段用途，能否进入筛选 SQL 仍由提交位置和运行时配置决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public enum FilterFieldSource {

    /**
     * 常规表格字段；来源标记本身不保证该字段已出现在 SELECT 投影中
     */
    RESULT_FIELD,

    /**
     * 不在当前分页结果中，但业务上需要作为筛选条件的字段
     */
    FILTER_ONLY
}
