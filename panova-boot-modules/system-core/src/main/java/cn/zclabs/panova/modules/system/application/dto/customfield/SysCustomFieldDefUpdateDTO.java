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

package cn.zclabs.panova.modules.system.application.dto.customfield;

import cn.zclabs.panova.modules.system.api.enums.CustomFieldType;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 更新自定义字段定义请求，实体编码与字段键创建后不可修改
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-12-05
 */
@Getter
@Setter
@Schema(title = "更新自定义字段定义", description = "修改自定义字段的展示名称、类型配置与显示属性，字段键不可修改。")
public class SysCustomFieldDefUpdateDTO implements Serializable {

    @Serial
    private static final long serialVersionUID = 6713906474821185001L;

    /**
     * 主键 ID
     */
    @NotNull(message = "{system.custom-field.validation.id.required}")
    @Schema(title = "字段定义 ID", description = "唯一标识。", example = "1")
    private Long id;

    /**
     * 乐观锁版本号
     */
    @NotNull(message = "{common.validation.version.required}")
    @Min(value = 0, message = "{common.validation.version.required}")
    @Schema(title = "版本号", description = "更新时携带的乐观锁版本号。", example = "0")
    private Integer version;

    /**
     * 字段展示名称
     */
    @NotBlank(message = "{system.custom-field.validation.label.required}")
    @Size(max = 64, message = "{system.custom-field.validation.label.size}")
    @Schema(title = "字段名称", description = "表单与表格展示的字段名称。", example = "季节")
    private String label;

    /**
     * 字段类型
     */
    @NotNull(message = "{system.custom-field.validation.field-type.required}")
    @Schema(title = "字段类型", description = "支持的 7 种数据类型。", example = "TEXT")
    private CustomFieldType fieldType;

    /**
     * 字典编码，仅 DICT 类型必填
     */
    @Size(max = 64, message = "{system.custom-field.validation.dict-code.size}")
    @Schema(title = "字典编码", description = "字段类型为 DICT 时引用的数据字典编码。", example = "sales_bill_type")
    private String dictCode;

    /**
     * 静态选项列表，仅 SELECT 类型必填
     */
    @Size(max = 100, message = "{system.custom-field.validation.options.size}")
    @Schema(title = "静态选项", description = "字段类型为 SELECT 时的非空字符串选项数组。")
    private List<@Size(max = 128, message = "{system.custom-field.validation.option.size}") String> options;

    /**
     * 是否必填
     */
    @NotNull(message = "{system.custom-field.validation.required.required}")
    @Schema(title = "是否必填", description = "业务录入时是否必须填写该字段。", example = "false")
    private Boolean required;

    /**
     * 是否在表格中展示
     */
    @NotNull(message = "{system.custom-field.validation.show-in-table.required}")
    @Schema(title = "表格展示", description = "是否在业务列表表格中展示该列。", example = "true")
    private Boolean showInTable;

    /**
     * 是否开放高级筛选
     */
    @NotNull(message = "{system.custom-field.validation.filterable.required}")
    @Schema(title = "开放筛选", description = "是否纳入业务表格的高级筛选目录。", example = "true")
    private Boolean filterable;

    /**
     * 是否纳入字段级权限管控，未传时保持原值
     */
    @Schema(title = "字段权限", description = "开启后纳入角色字段权限配置，关闭前须先清除显式角色限制。", example = "false")
    private Boolean permissionControlled;

    /**
     * 排序值
     */
    @NotNull(message = "{system.custom-field.validation.sort.required}")
    @Schema(title = "排序", description = "显示排序，越小越靠前。", example = "10")
    private Integer sort;
}
