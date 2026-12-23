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

package cn.zclabs.panova.modules.system.infrastructure.persistence.dataobject;

import cn.zclabs.panova.common.entity.HasCreated;
import cn.zclabs.panova.common.entity.HasTenant;
import cn.zclabs.panova.common.entity.HasUpdated;
import cn.zclabs.panova.common.entity.HasVersion;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.*;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.io.Serializable;
import java.time.Instant;

/**
 * 通用回收站数据对象，映射 {@code sys_recycle_bin} 表
 * <p>
 * 同表保存平台后台（{@code tenant_id IS NULL}）与租户工作区记录，且后台清理任务需跨工作区扫描到期记录，
 * 因此不走租户拦截器，由仓储按工作区显式限定范围；本表不设逻辑删除列，也不启用变更追踪
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@TenantIgnoreTable
@TableName("sys_recycle_bin")
public class SysRecycleBinDO implements Serializable, HasCreated, HasUpdated, HasVersion, HasTenant {

    @Serial
    private static final long serialVersionUID = 8137462950184726391L;

    /**
     * 主键 ID
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 工作区类型：1 表示平台后台，2 表示租户工作区
     */
    private Integer workspaceType;

    /**
     * 业务类型编码
     */
    private String bizType;

    /**
     * 被删除业务记录的主表主键 ID
     */
    private Long bizId;

    /**
     * 业务单据编号或编码
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String bizNo;

    /**
     * 业务展示标题或名称
     */
    private String bizTitle;

    /**
     * 删除时留存的关键只读摘要 JSONB
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class,
        updateStrategy = FieldStrategy.ALWAYS)
    private String snapshotSummary;

    /**
     * 原业务记录所属组织 ID
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long orgId;

    /**
     * 原业务记录所属部门 ID
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Long deptId;

    /**
     * 逻辑删除时间
     */
    private Instant deletedAt;

    /**
     * 执行删除的用户 ID
     */
    private Long deletedBy;

    /**
     * 执行删除的用户名称
     */
    private String deletedByName;

    /**
     * 自动物理清理到期时间，清空后表示永久保留
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Instant expireAt;

    /**
     * 回收站状态：0 可恢复，1 已恢复，2 已彻底清理
     */
    private Integer status;

    /**
     * 恢复时间
     */
    private Instant restoredAt;

    /**
     * 执行恢复的用户 ID
     */
    private Long restoredBy;

    /**
     * 执行恢复的用户名称
     */
    private String restoredByName;

    /**
     * 归属租户 ID，平台后台记录为空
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
}
