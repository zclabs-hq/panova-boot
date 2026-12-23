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

package cn.zclabs.panova.common.constants;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

/**
 * 审计字段常量定义，统一系统默认操作人标识
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-05-01
 */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuditConstants {

    /**
     * 系统默认操作人 ID
     *
     * @since 1.0.0 - 2026-05-01
     */
    public static final Long SYSTEM_USER_ID = 1L;

    /**
     * 系统默认操作人名称
     *
     * @since 1.0.0 - 2026-05-01
     */
    public static final String SYSTEM_USER_NAME = "系统用户";
}
