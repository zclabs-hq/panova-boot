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
 * 筛选值在客户端使用的编辑类型
 * <p>
 * 属于跨模块字段元数据协议；服务端内部的数据库标量类型推断不通过本枚举暴露
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@ContractEnum
public enum FilterValueKind {
    /**
     * 文本
     */
    TEXT,

    /**
     * 数字
     */
    NUMBER,

    /**
     * 布尔值
     */
    BOOLEAN,

    /**
     * 日期
     */
    DATE,

    /**
     * 日期时间
     */
    DATETIME,

    /**
     * 选项值
     */
    OPTION
}
