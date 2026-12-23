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

package cn.zclabs.panova.modules.system.domain.enums;

/**
 * 投递的接收人类型
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
public enum MessageReceiverType {

    /**
     * 内部用户
     */
    USER,

    /**
     * 外部邮箱或手机号
     */
    EXTERNAL
}
