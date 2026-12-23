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
 * 筛选字段开放配置的数据对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_table_filter_field", autoResultMap = true, excludeProperty = {"tenantId"})
public class SysTableFilterFieldDO extends BaseDO {

    /**
     * 序列化版本号
     */
    @Serial
    private static final long serialVersionUID = 5152043182293848033L;

    /**
     * 表格标识
     */
    private String tableKey;

    /**
     * 候选字段标识
     */
    private String fieldKey;

    /**
     * 页面展示名称
     */
    private String fieldName;

    /**
     * 国际化资源键
     */
    private String i18nKey;

    /**
     * 值编辑类型
     */
    private String valueKind;

    /**
     * 允许操作符的 JSON 数组
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class)
    private String allowedOperators;

    /**
     * 新增规则时使用的默认操作符
     */
    private String defaultOperator;

    /**
     * 选项来源类型
     */
    private String valueSource;

    /**
     * 字典编码
     * 选项方式改为直接输入时必须真正写入 NULL，否则会留下旧字典编码，触发
     * {@code ck_sys_table_filter_field_value_source}
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String valueSourceKey;

    /**
     * 是否开放为筛选条件
     */
    private Integer filterActive;

    /**
     * 基础筛选栏是否默认展示
     */
    private Integer basicBarVisible;

    /**
     * 基础筛选栏是否不可移除
     */
    private Integer basicBarPinned;

    /**
     * 是否必须提供查询条件：0-否 1-是
     */
    private Integer queryRequired;

    /**
     * 基础筛选栏默认宽度档位，只允许 1 到 4
     */
    private Integer basicBarWidth;

    /**
     * 基础筛选栏最大宽度档位，不得小于默认宽度
     */
    private Integer basicBarMaxWidth;

    /**
     * 默认筛选值 JSON
     * 从字典改回直接输入时要能清空旧选项值，不能被 NOT_NULL 更新策略跳过
     */
    @TableField(jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class, updateStrategy = FieldStrategy.ALWAYS)
    private String defaultValue;

    /**
     * 配置列表展示顺序
     */
    private Integer displayOrder;

    /**
     * 提交位置：FILTER / QUERY
     */
    private String submitTarget;
}
