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
 * 公告阅读要求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@ContractEnum(dict = true)
public enum AnnouncementReadRequirement {

    /**
     * 无要求，可以通过“全部已读”标记
     */
    NONE,

    /**
     * 必读，打开详情后才记为已读
     */
    REQUIRED,

    /**
     * 必读并回执，打开详情后记为已读，还须主动回执
     */
    RECEIPT
}
