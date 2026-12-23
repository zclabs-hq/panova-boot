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

import cn.zclabs.panova.infrastructure.persistence.changetracking.ChangeTracked;
import cn.zclabs.panova.infrastructure.persistence.dataobject.BaseDO;
import cn.zclabs.panova.infrastructure.persistence.mybatis.JsonbStringTypeHandler;
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;
import java.time.LocalDate;

/**
 * 租户数据对象，映射 sys_tenant 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-01
 */
@Getter
@Setter
@ChangeTracked
@TenantIgnoreTable
@TableName(value = "sys_tenant", autoResultMap = true, excludeProperty = {"tenantId"})
public class SysTenantDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 4287312841509273471L;

    /**
     * 租户名称（简称），列表与选择器等场景默认展示
     */
    private String name;

    /**
     * 租户全称，用于正式抬头等需要完整名称的场景；deleted = 0 范围内唯一
     */
    private String fullName;

    /**
     * 租户编码，全局唯一（部分唯一索引：deleted = 0）
     */
    private String code;

    /**
     * 租户所有者用户ID，关联 sys_user.id
     */
    private Long ownerUserId;

    /**
     * 关联套餐 ID
     */
    private Long planId;

    /**
     * 单独配额，缺少项目表示继承
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String quotaOverrides;

    /**
     * 关联套餐名称，只在带套餐的查询中读出
     */
    @TableField(exist = false)
    private String planName;

    /**
     * 关联套餐宽限天数，只在带套餐的查询中读出
     */
    @TableField(exist = false)
    private Integer graceDays;

    /**
     * 关联套餐配额 JSON，只在带套餐的查询中读出
     */
    @TableField(exist = false)
    private String planQuotas;

    /**
     * 租户到期日期；NULL 表示无期限，更新时始终写入，清空即改为长期有效
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private LocalDate expiredDate;

    /**
     * 新文件使用的存储标识；更新时始终写入，清空即恢复使用平台默认存储
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String fileStorageCode;

    /**
     * 租户描述信息；更新时始终写入，清空即删除原描述
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /**
     * 租户生命周期：1-ACTIVE 启用 0-DISABLED 禁用 2-ARCHIVED 归档
     */
    private Integer status;
}
