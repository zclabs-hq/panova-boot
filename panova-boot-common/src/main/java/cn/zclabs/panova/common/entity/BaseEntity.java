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

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 领域实体基类，统一维护主键、审计字段与乐观锁版本号
 * 采用 {@code @SuperBuilder} 使子实体可沿继承链构建全部字段（含审计字段），与 {@code BaseVO} 保持一致的构建风格
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@AllArgsConstructor
public abstract class BaseEntity implements HasCreated, HasUpdated, HasVersion, Serializable {

    @Serial
    private static final long serialVersionUID = 4654817995277513681L;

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

    /**
     * 乐观锁版本号
     */
    private Integer version;
}
