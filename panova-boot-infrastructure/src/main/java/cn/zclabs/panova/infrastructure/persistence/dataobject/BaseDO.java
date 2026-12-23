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

package cn.zclabs.panova.infrastructure.persistence.dataobject;

import cn.zclabs.panova.common.entity.*;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 持久化实体共用的主键、审计、租户、逻辑删除和乐观锁字段
 * 全局表的租户可见范围由 RepositoryImpl 限定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
@Getter
@Setter
public abstract class BaseDO implements Serializable, HasCreated, HasUpdated, HasDeleted, HasVersion, HasTenant {

    /**
     * 基础持久化对象的序列化版本
     */
    @Serial
    private static final long serialVersionUID = 1536450458472095285L;

    /**
     * 主键（雪花算法）
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 租户 ID，插入时由 AuditFieldFillHandler 按租户上下文填充
     * 平台上下文不自动提供租户 ID，也不清除对象上已有的合法租户归属
     */
    @TableField(value = "tenant_id", fill = FieldFill.INSERT)
    private Long tenantId;

    /**
     * 创建时间
     */
    @TableField(value = "created_at", fill = FieldFill.INSERT)
    private Instant createdAt;

    /**
     * 创建人 ID
     */
    @TableField(value = "created_by", fill = FieldFill.INSERT)
    private Long createdBy;

    /**
     * 创建人名称
     */
    @TableField(value = "created_by_name", fill = FieldFill.INSERT)
    private String createdByName;

    /**
     * 更新时间
     */
    @TableField(value = "updated_at", fill = FieldFill.INSERT_UPDATE)
    private Instant updatedAt;

    /**
     * 更新人 ID
     */
    @TableField(value = "updated_by", fill = FieldFill.INSERT_UPDATE)
    private Long updatedBy;

    /**
     * 更新人名称
     */
    @TableField(value = "updated_by_name", fill = FieldFill.INSERT_UPDATE)
    private String updatedByName;

    /**
     * 乐观锁版本号，插入时由 AuditFieldFillHandler 填充初始值 0
     */
    @Version
    @TableField(value = "version", fill = FieldFill.INSERT)
    private Integer version;

    /**
     * 逻辑删除标识：0=未删除，1=已删除
     */
    @TableLogic(value = "0", delval = "1")
    @TableField(value = "deleted")
    private Integer deleted;
}
