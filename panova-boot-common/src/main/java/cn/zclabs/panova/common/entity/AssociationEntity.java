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

import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 关联表领域实体基类，仅维护主键与审计字段，不携带乐观锁版本号
 * <p>
 * 关联表只新增或删除记录，不会按行更新，因此不需要 version 字段；与 {@link BaseEntity} 分开可以避免写入无用字段
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Getter
@Setter
public abstract class AssociationEntity implements HasCreated, HasUpdated, Serializable {

    @Serial
    private static final long serialVersionUID = -5881286016240414626L;

    /**
     * 主键
     */
    private Long id;

    /**
     * 创建时间
     */
    private Instant createdAt;

    /**
     * 创建人 ID
     */
    private Long createdBy;

    /**
     * 创建人名称
     */
    private String createdByName;

    /**
     * 更新时间
     */
    private Instant updatedAt;

    /**
     * 更新人 ID
     */
    private Long updatedBy;

    /**
     * 更新人名称
     */
    private String updatedByName;
}
