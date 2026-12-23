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
 * 筛选选项的受控来源
 * <p>
 * {@code DICT} 时 optionKey 表示字典编码
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@ContractEnum(dict = true)
public enum FilterOptionType {
    /**
     * 不需要加载选项
     */
    NONE,

    /**
     * 从数据字典读取选项
     */
    DICT,

    /**
     * 选项由字段定义直接给出，用于授权筛选的归属字段，页面筛选设置不能选择
     */
    FIXED
}
