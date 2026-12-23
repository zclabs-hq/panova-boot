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

package cn.zclabs.panova.modules.system.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 自定义字段支持的数据类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@ContractEnum(dict = true)
public enum CustomFieldType {

    /**
     * 文本
     */
    TEXT,

    /**
     * 整数
     */
    NUMBER,

    /**
     * 小数
     */
    DECIMAL,

    /**
     * 日期（ISO yyyy-MM-dd）
     */
    DATE,

    /**
     * 布尔
     */
    BOOLEAN,

    /**
     * 单选下拉
     */
    SELECT,

    /**
     * 数据字典下拉
     */
    DICT
}
