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
 * 消息来源
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-18
 */
@ContractEnum(dict = true)
public enum MessageSourceType {

    /**
     * 业务代码通过 {@code SysMessageApi} 发送
     */
    BUSINESS,

    /**
     * 管理员在发送记录页面手动发送
     */
    MANUAL,

    /**
     * 公告发布
     */
    ANNOUNCEMENT,

    /**
     * 管理员真实测试发送，保存记录并计量
     */
    TEST
}
