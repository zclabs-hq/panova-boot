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

package cn.zclabs.panova.common.enums;

/**
 * 接收人规则的方式：最终接收人 = 所有包含规则的并集 − 所有排除规则的并集
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@ContractEnum(dict = true)
public enum ReceiverRuleMode {

    /**
     * 包含
     */
    INCLUDE,

    /**
     * 排除
     */
    EXCLUDE
}
