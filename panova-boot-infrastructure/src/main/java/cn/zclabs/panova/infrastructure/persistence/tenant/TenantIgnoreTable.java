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

import java.lang.annotation.*;

/**
 * 标记不追加统一租户条件的实体表，可见范围由 RepositoryImpl 限定，仅影响当前表
 * 同时登记为数据资源时须限定平台工作区，无 DO 的表使用 {@link TenantIgnoreTableProvider}
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Documented
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface TenantIgnoreTable {
}
