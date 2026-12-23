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

package cn.zclabs.panova.infrastructure.persistence.tenant;

import java.util.Set;

/**
 * 声明哪些没有对应 DO 的物理表跳过统一租户过滤
 * 有 DO 的表通过 {@link TenantIgnoreTable} 声明
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
public interface TenantIgnoreTableProvider {

    /**
     * 返回不追加统一租户条件的物理表名，不带 schema
     *
     * @return {@link Set} 物理表名
     * @author payne.zhuang
     * @since 1.0.0 - 2026-02-01
     */
    Set<String> tableNames();
}
