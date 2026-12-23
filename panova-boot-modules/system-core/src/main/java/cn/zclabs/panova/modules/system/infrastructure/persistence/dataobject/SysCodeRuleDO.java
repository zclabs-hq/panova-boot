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
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * 编码规则数据对象，映射 sys_code_rule 表
 * <p>
 * 租户要读平台规则，排除统一租户条件，由仓储实现显式限定工作区
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-04-25
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_code_rule")
public class SysCodeRuleDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = -3146871907351255012L;

    /**
     * 规则编码
     */
    private String ruleCode;

    /**
     * 规则名称，原文或 i18n 键，仅平台规则
     */
    private String ruleName;

    /**
     * 编号最大长度，仅平台规则
     */
    private Integer maxLength;

    /**
     * 业务变量声明 JSON，仅平台规则
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String variables;

    /**
     * 段列表 JSON
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String segments;

    /**
     * 重置周期
     */
    private String resetCycle;

    /**
     * 独立计数维度 JSON
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String sequenceDimensions;

    /**
     * 日期来源
     */
    private String dateSource;

    /**
     * 溢出策略
     */
    private String overflowPolicy;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;
}
