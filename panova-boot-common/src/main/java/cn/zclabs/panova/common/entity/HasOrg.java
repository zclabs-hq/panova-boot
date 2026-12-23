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

package cn.zclabs.panova.common.entity;

/**
 * 支持新增时自动填充所属组织的对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface HasOrg {

    /**
     * 获取所属组织 ID
     *
     * @return {@link Long} 组织 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    Long getOrgId();
}
