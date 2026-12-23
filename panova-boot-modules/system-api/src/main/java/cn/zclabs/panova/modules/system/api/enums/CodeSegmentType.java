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
 * 编码规则的段种类
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@ContractEnum(dict = true)
public enum CodeSegmentType {

    /**
     * 文本，原样输出
     */
    TEXT,

    /**
     * 日期，按白名单格式输出
     */
    DATE,

    /**
     * 流水号，系统自动累加
     */
    SEQUENCE,

    /**
     * 变量值，可截取
     */
    VARIABLE,

    /**
     * 映射值，变量值按对照表转换后输出
     */
    MAPPING
}
