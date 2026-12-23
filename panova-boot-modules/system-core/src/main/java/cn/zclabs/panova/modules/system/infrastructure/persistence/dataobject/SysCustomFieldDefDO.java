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
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;
import org.apache.ibatis.type.JdbcType;

import java.io.Serial;

/**
 * 租户自定义字段定义数据对象，映射 sys_custom_field_def 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@ChangeTracked
@TableName("sys_custom_field_def")
public class SysCustomFieldDefDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 851757714396973003L;

    /**
     * 业务实体编码，创建后不可修改
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String entityCode;

    /**
     * 字段键，创建后不可修改
     */
    @TableField(updateStrategy = FieldStrategy.NEVER)
    private String fieldKey;

    /**
     * 字段展示名称
     */
    private String label;

    /**
     * 字段类型
     */
    private String fieldType;

    /**
     * 字典编码，切换为非字典类型时置空
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String dictCode;

    /**
     * 静态选项字符串数组 JSON，切换为非单选类型时置空
     */
    @TableField(value = "options_json", jdbcType = JdbcType.OTHER, typeHandler = JsonbStringTypeHandler.class,
        updateStrategy = FieldStrategy.ALWAYS)
    private String optionsJson;

    /**
     * 是否必填
     */
    private Boolean required;

    /**
     * 是否在表格中展示
     */
    private Boolean showInTable;

    /**
     * 是否开放高级筛选
     */
    private Boolean filterable;

    /**
     * 是否纳入字段级权限管控
     */
    private Boolean permissionControlled;

    /**
     * 排序值
     */
    private Integer sort;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;
}
