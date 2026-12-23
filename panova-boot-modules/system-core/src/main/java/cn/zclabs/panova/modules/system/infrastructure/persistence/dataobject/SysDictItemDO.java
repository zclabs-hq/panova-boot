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
 * 字典项数据对象，映射 sys_dict_item 表
 * <p>
 * 字典项的租户 ID 仅保存在父字典中
 * 分页查询时读取父字典的 {@code tenant_id}，供前端识别平台字典的子项
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-31
 */
@Getter
@Setter
@TenantIgnoreTable
@ChangeTracked
@TableName(value = "sys_dict_item")
public class SysDictItemDO extends BaseDO {

    @Serial
    private static final long serialVersionUID = 3109204761524836712L;

    /**
     * 分页查询回填的父字典租户 ID，父字典归平台时为 {@code null}，仅供读取
     */
    @TableField(exist = false)
    private Long tenantId;

    /**
     * 所属字典 ID
     */
    private Long dictId;

    /**
     * 冗余字典编码
     */
    private String dictCode;

    /**
     * 展示文本
     */
    private String label;

    /**
     * 字典值（统一字符串存储）
     */
    private String value;

    /**
     * 描述；更新时始终写入，清空即删除原描述
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String description;

    /**
     * 扩展 JSON 字符串（如 en-US、color、icon 等前端展示属性）；更新时始终写入，清空即删除扩展属性
     */
    @TableField(updateStrategy = FieldStrategy.ALWAYS)
    private String extra;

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
