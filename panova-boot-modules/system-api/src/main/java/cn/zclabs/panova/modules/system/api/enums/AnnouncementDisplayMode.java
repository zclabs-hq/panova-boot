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
 * 公告展示方式，可以多选；公告栏始终展示
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@ContractEnum(dict = true)
public enum AnnouncementDisplayMode {

    /**
     * 公告栏
     */
    BOARD,

    /**
     * 登录或刷新页面时弹窗
     */
    POPUP,

    /**
     * 有效期内显示顶部横幅
     */
    BANNER
}
