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

package cn.zclabs.panova.modules.system.domain.constants;

/**
 * 系统模块表格标识，供 Controller 与 Mapper 共用；值与前端和字段配置保持一致
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
public final class SystemTableKeys {

    /**
     * 平台用户分页
     */
    public static final String PLATFORM_USER = "platform.system.user";

    /**
     * 租户用户分页
     */
    public static final String WORKSPACE_USER = "workspace.system.user";

    private SystemTableKeys() {
    }
}
