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
 * 平台用户列表按是否持有平台角色进行分类
 * <p>
 * 只作用于平台侧用户分页的查询范围，不表示当前工作区，也不参与权限判定或租户数据隔离
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@ContractEnum(dict = true)
public enum PlatformRoleFilter {

    /**
     * 平台用户：持有至少一个平台角色绑定的账号
     */
    PLATFORM_USER,

    /**
     * 租户用户：不持有任何平台角色绑定的账号
     */
    TENANT_USER
}
