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
 * 公告状态
 * <p>
 * 草稿可直接发布或预约；预约到点由后台发布，发布后到达过期时间变为已过期，也可以手动撤回
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@ContractEnum(dict = true)
public enum AnnouncementStatus {

    /**
     * 草稿，没有编号
     */
    DRAFT,

    /**
     * 已预约，等待定时发布
     */
    SCHEDULED,

    /**
     * 已发布
     */
    PUBLISHED,

    /**
     * 已过期，从个人列表下线
     */
    EXPIRED,

    /**
     * 已撤回，从个人列表移除
     */
    WITHDRAWN
}
