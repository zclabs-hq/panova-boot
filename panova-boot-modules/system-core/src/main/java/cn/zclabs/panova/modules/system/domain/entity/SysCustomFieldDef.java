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

package cn.zclabs.panova.modules.system.domain.entity;

import cn.zclabs.panova.common.entity.BaseEntity;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;

/**
 * 租户自定义字段定义领域实体
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
public class SysCustomFieldDef extends BaseEntity {

    @Serial
    private static final long serialVersionUID = 346441803210687522L;

    /**
     * 文本类型自定义字段的最大字符长度
     */
    public static final int MAX_TEXT_LENGTH = 500;

    /**
     * 业务实体编码
     */
    private String entityCode;

    /**
     * 字段键，创建后不可修改
     */
    private String fieldKey;

    /**
     * 字段展示名称
     */
    private String label;

    /**
     * 字段类型
     */
    private CustomFieldType fieldType;

    /**
     * 字典编码，仅 DICT 类型有效
     */
    private String dictCode;

    /**
     * 静态选项列表，仅 SELECT 类型有效
     */
    private List<String> options;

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
     * 排序值，越小越靠前
     */
    private Integer sort;

    /**
     * 状态，0 停用，1 启用
     */
    private Integer status;
}
