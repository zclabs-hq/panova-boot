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

import cn.zclabs.panova.common.enums.ContractEnum;

/**
 * 角色用户分配类型，按角色批量绑定或解绑用户时区分操作
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@ContractEnum
public enum RoleUserAssignType {

    /**
     * 绑定，只新增缺失的关联
     */
    BIND,

    /**
     * 解绑，只移除指定的关联
     */
    UNBIND
}
