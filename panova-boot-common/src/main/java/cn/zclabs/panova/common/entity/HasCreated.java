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

import java.time.Instant;

/**
 * 标记接口：表示实现类具有创建审计字段（创建时间、创建人 ID、创建人名称）
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public interface HasCreated {

    /**
     * 获取创建时间
     *
     * @return {@link Instant} 创建时间
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    Instant getCreatedAt();

    /**
     * 获取创建人 ID
     *
     * @return {@link Long} 创建人 ID
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    Long getCreatedBy();

    /**
     * 获取创建人名称
     *
     * @return {@link String} 创建人名称
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    String getCreatedByName();
}
