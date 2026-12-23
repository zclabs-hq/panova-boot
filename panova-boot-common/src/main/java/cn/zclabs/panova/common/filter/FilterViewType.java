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
 * 用户保存的筛选视图类型
 * <p>
 * 基础筛选与高级筛选互斥，保存时由当前工作模式决定类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-20
 */
@ContractEnum(dict = true)
public enum FilterViewType {
    /**
     * 基础筛选：扁平 AND 条件加显示字段布局
     */
    BASIC,

    /**
     * 高级筛选：完整条件树
     */
    ADVANCED
}
