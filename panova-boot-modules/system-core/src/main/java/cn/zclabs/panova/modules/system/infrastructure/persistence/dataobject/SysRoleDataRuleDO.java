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
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * 角色数据规则数据对象，映射 sys_role_data_rule
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-21
 */
@Getter
@Setter
@ChangeTracked
@TableName(value = "sys_role_data_rule", autoResultMap = true)
public class SysRoleDataRuleDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 582736419027364851L;

    /**
     * 角色 ID
     */
    private Long roleId;

    /**
     * 数据资源编码
     */
    private String resourceCode;

    /**
     * READ 或 WRITE
     */
    private String action;

    /**
     * 结构范围类型
     */
    private String scopeType;

    /**
     * 自定义范围 ID 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String scopeIds;

    /**
     * 授权筛选表达式
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String scopeFilter;
}
