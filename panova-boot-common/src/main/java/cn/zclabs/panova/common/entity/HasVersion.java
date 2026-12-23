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
 * 标记接口：表示实现类具有乐观锁版本号字段，插入时由 {@code AuditFieldFillHandler} 自动填充初始值 0
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public interface HasVersion {

    /**
     * 获取乐观锁版本号
     *
     * @return {@link Integer} 版本号
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    Integer getVersion();
}
