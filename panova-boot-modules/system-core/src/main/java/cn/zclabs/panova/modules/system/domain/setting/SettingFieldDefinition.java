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

package cn.zclabs.panova.modules.system.domain.setting;

import cn.zclabs.panova.modules.system.api.enums.SettingFieldAccess;

/**
 * 设置字段代码定义
 *
 * @param fieldKey      record 字段名；仅作为代码访问策略与展示字典之间的稳定适配键
 * @param defaultAccess 初始租户访问级别
 * @param accessLocked  访问级别是否锁定；锁定字段始终按 {@code defaultAccess} 生效，平台不能调整，也不采用租户值
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
public record SettingFieldDefinition(
    String fieldKey,
    SettingFieldAccess defaultAccess,
    boolean accessLocked) {
}
