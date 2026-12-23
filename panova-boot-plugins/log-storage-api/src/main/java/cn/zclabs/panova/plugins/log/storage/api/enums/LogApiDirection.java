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

package cn.zclabs.panova.plugins.log.storage.api.enums;

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 接口日志方向，对应 log_api.direction；只区分入站过滤器与出站拦截器两条采集路径，不用于操作或登录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-03
 */
@ContractEnum(dict = true)
public enum LogApiDirection {

    /**
     * 入站
     */
    INBOUND,

    /**
     * 出站
     */
    OUTBOUND
}
