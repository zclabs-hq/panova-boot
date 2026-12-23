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

/**
 * 套餐持久化对象，平台统一维护
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-07
 */
@Getter
@Setter
@ChangeTracked
@TenantIgnoreTable
@TableName(value = "sys_tenant_plan", autoResultMap = true, excludeProperty = {"tenantId"})
public class SysTenantPlanDO extends BaseDO {
    @Serial
    private static final long serialVersionUID = 1930946680549523643L;

    /**
     * 套餐编码
     */
    private String code;

    /**
     * 套餐名称
     */
    private String name;

    /**
     * 套餐说明
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /**
     * 开通菜单模板
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String menuIds;

    /**
     * 配额，负一不限、零无额度
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String quotas;

    /**
     * 默认有效天数，空表示长期
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private Integer defaultDays;

    /**
     * 到期宽限天数
     */
    private Integer graceDays;

    /**
     * 排序
     */
    private Integer sort;

    /**
     * 启用状态
     */
    private Integer status;

}
