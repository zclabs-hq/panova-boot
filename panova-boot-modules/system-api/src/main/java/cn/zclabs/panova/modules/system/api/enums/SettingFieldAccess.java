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
 * 设置字段对租户的开放级别
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@ContractEnum(dict = true)
public enum SettingFieldAccess {

    /**
     * 平台专属：租户设置页隐藏，不能保存租户值
     */
    PLATFORM_ONLY,

    /**
     * 租户只读：租户可查看，只有平台管理员可以保存租户值
     */
    TENANT_READ_ONLY,

    /**
     * 租户可配置：租户管理员与平台管理员都可以保存租户值
     */
    TENANT_EDITABLE;

    /**
     * 判断字段是否在租户设置页可见
     *
     * @return {@code boolean} true 表示租户可见
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean isTenantVisible() {
        return this != PLATFORM_ONLY;
    }

    /**
     * 判断租户管理员是否可以编辑字段
     *
     * @return {@code boolean} true 表示租户管理员可编辑
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-31
     */
    public boolean isTenantEditable() {
        return this == TENANT_EDITABLE;
    }
}
