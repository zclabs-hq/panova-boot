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

package cn.zclabs.panova.modules.system.controller.vo.customfield;

import cn.zclabs.panova.common.core.BaseVO;
import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;

/**
 * 自定义字段定义响应对象
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Schema(title = "自定义字段定义", description = "租户自定义的业务扩展字段元数据。")
public class SysCustomFieldDefVO extends BaseVO {

    @Serial
    private static final long serialVersionUID = -7392360978889941554L;

    /**
     * 业务实体编码
     */
    @Schema(title = "业务实体编码", description = "字段所属的业务实体编码。", example = "sales.order")
    private String entityCode;

    /**
     * 字段键
     */
    @Schema(title = "字段键", description = "字段存储键，创建后不可修改。", example = "season")
    private String fieldKey;

    /**
     * 字段展示名称
     */
    @Schema(title = "字段名称", description = "界面展示的字段名称。", example = "季节")
    private String label;

    /**
     * 字段类型
     */
    @Schema(title = "字段类型", description = "字段数据类型。", example = "TEXT")
    private CustomFieldType fieldType;

    /**
     * 字典编码
     */
    @Schema(title = "字典编码", description = "DICT 类型引用的字典编码。", example = "sales_bill_type")
    private String dictCode;

    /**
     * 静态选项列表
     */
    @Schema(title = "静态选项", description = "SELECT 类型的预设选项列表。")
    private List<String> options;

    /**
     * 是否必填
     */
    @Schema(title = "是否必填", description = "录入时是否必填。", example = "false")
    private Boolean required;

    /**
     * 是否在表格中展示
     */
    @Schema(title = "表格展示", description = "是否在业务表格列中展示。", example = "true")
    private Boolean showInTable;

    /**
     * 是否开放高级筛选
     */
    @Schema(title = "开放筛选", description = "是否支持高级筛选。", example = "true")
    private Boolean filterable;

    /**
     * 是否纳入字段级权限管控
     */
    @Schema(title = "字段权限", description = "开启后可在角色字段权限中按可编辑、只读或隐藏单独授权。", example = "false")
    private Boolean permissionControlled;

    /**
     * 排序值
     */
    @Schema(title = "排序", description = "显示排序，越小越靠前。", example = "10")
    private Integer sort;

    /**
     * 状态，0 停用，1 启用
     */
    @Schema(title = "状态", description = "0 停用，1 启用。", example = "1")
    private Integer status;
}
