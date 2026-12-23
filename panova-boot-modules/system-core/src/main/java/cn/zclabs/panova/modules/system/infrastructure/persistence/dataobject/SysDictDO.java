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
import cn.zclabs.panova.infrastructure.persistence.tenant.TenantIgnoreTable;
import com.baomidou.mybatisplus.annotation.FieldStrategy;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;

/**
 * 字典数据对象，映射 sys_dict 表
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName("sys_dict")
public class SysDictDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 8231710482093810124L;

    /**
     * 字典名称
     */
    private String name;

    /**
     * 字典编码，全局唯一
     */
    private String code;

    /**
     * 描述；更新时始终写入，清空即删除原描述
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /**
     * 是否系统内置：0-否 1-是
     */
    private Integer builtin;

    /**
     * 排序值
     */
    private Integer sort;

    /**
     * 状态：0-禁用 1-启用
     */
    private Integer status;
}
