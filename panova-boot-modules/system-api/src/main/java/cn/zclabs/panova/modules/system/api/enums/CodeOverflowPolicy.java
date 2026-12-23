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
 * 流水号超过配置位数时的处理方式
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-26
 */
@ContractEnum(dict = true)
public enum CodeOverflowPolicy {

    /**
     * 自动扩位，例如 3 位流水用到 999 后继续生成 1000
     */
    EXPAND,

    /**
     * 拒绝生成，提示管理员调整位数
     */
    REJECT
}
