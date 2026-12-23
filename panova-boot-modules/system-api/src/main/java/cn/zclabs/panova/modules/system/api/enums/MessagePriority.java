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
 * 消息优先级，场景声明默认值
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@ContractEnum(dict = true)
public enum MessagePriority {

    /**
     * 普通
     */
    NORMAL,

    /**
     * 重要
     */
    IMPORTANT,

    /**
     * 紧急
     */
    URGENT
}
