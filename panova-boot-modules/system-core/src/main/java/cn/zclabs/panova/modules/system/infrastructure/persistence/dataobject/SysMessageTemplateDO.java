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
import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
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
 * 工作区模板表映射，带版本校验的物理删除，查询须显式限定工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-11
 */
@Getter
@Setter
@ChangeTracked
@TenantIgnoreTable
@TableName("sys_message_template")
public class SysMessageTemplateDO implements Serializable, HasCreated, HasUpdated, HasVersion, HasTenant {

    @Serial
    private static final long serialVersionUID = 5208319746625378094L;

    /**
     * 主键 ID
     */
    @TableId(value = "id", type = IdType.ASSIGN_ID)
    private Long id;

    /**
     * 模板编码，创建后不能修改；同一工作区内唯一
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String code;

    /**
     * 模板名称，同一工作区内唯一；预置模板为 i18n 键
     */
    private String name;

    /**
     * 已选语言，JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String locales;

    /**
     * 默认语言
     */
    private String defaultLocale;

    /**
     * 各渠道、各语言的内容，JSON 对象
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String contents;

    /**
     * 短信配置所属的渠道账号
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String smsChannelCode;

    /**
     * 备注
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String remark;

    /**
     * 所属租户 ID，平台模板为空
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
