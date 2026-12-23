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
 * IP 白名单生效范围，控制仅校验登录入口还是拦截工作区内全部已登录请求
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@ContractEnum(dict = true)
public enum IpAllowScope {

    /**
     * 仅校验登录、发送登录验证码、确认租户与切换租户等认证入口
     */
    LOGIN_ONLY,

    /**
     * 除认证入口外，同步拦截该工作区内全部已登录业务请求
     */
    ALL_REQUESTS
}
