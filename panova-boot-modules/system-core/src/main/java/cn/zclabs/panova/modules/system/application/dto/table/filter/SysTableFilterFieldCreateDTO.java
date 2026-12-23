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

package cn.zclabs.panova.modules.system.application.dto.table.filter;

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.modules.system.domain.constants.SystemTableKeys;
import cn.zclabs.panova.modules.system.domain.entity.SysTableFilterField;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.*;
import lombok.Getter;
import lombok.Setter;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 启用一条筛选字段配置
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
@Schema(title = "筛选字段创建请求", description = "用于提交筛选字段的创建信息。")
public class SysTableFilterFieldCreateDTO implements SysTableFilterFieldCommand, Serializable {

    @Serial
    private static final long serialVersionUID = 5730756072746190848L;

    /**
     * 后端注册的表格标识
     */
    @NotBlank(message = "{system.table-filter.validation.table-key.configure.required}")
    @Size(max = 128, message = "{system.table-filter.validation.table-key.max-length}")
    @Schema(title = "表格标识", description = "用于区分业务表格的稳定标识。", example = SystemTableKeys.PLATFORM_USER)
    private String tableKey;

    /**
     * 后端注册的候选字段标识
     */
    @NotBlank(message = "{system.table-filter.validation.field-key.required}")
    @Size(max = 64, message = "{system.table-filter.validation.field-key.max-length}")
    @Schema(title = "候选字段标识", description = "代码中登记的候选筛选字段标识。", example = "account")
    private String fieldKey;

    /**
     * 页面展示名称，为空时使用代码注册名称
     */
    @Size(max = 64, message = "{system.table-filter.validation.display-name.max-length}")
    @Schema(title = "页面展示名称", description = "筛选字段在页面上显示的名称。", example = "账号")
    private String fieldName;

    /**
     * 国际化资源键，为空时使用代码注册值
     */
    @Size(max = 128, message = "{system.table-filter.validation.i18n-key.max-length}")
    @Schema(title = "国际化资源键", description = "用于读取字段多语言文案的资源键。", example = "fields.account")
    private String i18nKey;

    /**
     * 允许使用的操作符，必须落在 QueryDTO 目录里
     */
    @NotEmpty(message = "{system.table-filter.validation.operators.required}")
    @Schema(title = "允许使用的操作符", description = "该筛选字段允许选择的操作符集合。")
    private List<@NotNull FilterOperator> allowedOperators;

    /**
     * 新增规则时默认使用的操作符
     */
    @NotNull(message = "{system.table-filter.validation.default-operator.required}")
    @Schema(title = "默认操作符", description = "筛选字段首次使用时默认选中的操作符。", example = "CONTAINS")
    private FilterOperator defaultOperator;

    /**
     * 普通物理字段的选项来源；只允许无选项或字典
     */
    @Schema(title = "选项来源类型", description = "筛选选项的数据来源类型。", example = "NONE")
    private FilterOptionType valueSource = FilterOptionType.NONE;

    /**
     * 字典编码；仅选项来源为字典时必填
     */
    @Size(max = 128, message = "{system.table-filter.validation.dict-code.max-length}")
    @Schema(title = "字典编码", description = "用于识别字典的业务编码。", example = "common_status")
    private String valueSourceKey;

    /**
     * 是否开放为筛选条件
     */
    @Schema(title = "筛选启停", description = "筛选启停：0 表示否，1 表示是。", example = "1")
    private Integer filterActive = FlagUtils.toValue(true);

    /**
     * 基础筛选栏是否默认展示
     */
    @Schema(title = "默认展示", description = "默认展示：0 表示否，1 表示是。", example = "1")
    private Integer basicBarVisible = FlagUtils.toValue(false);

    /**
     * 基础筛选栏是否不可移除
     */
    @Schema(title = "固定字段", description = "固定字段：0 表示否，1 表示是。", example = "0")
    private Integer basicBarPinned = FlagUtils.toValue(false);

    /**
     * 是否必须提供查询条件
     */
    @Schema(title = "必备查询", description = "查询时是否必须为该字段提供条件：0 表示否，1 表示是。", example = "0")
    private Integer queryRequired = FlagUtils.toValue(false);

    /**
     * 基础筛选栏默认宽度档位
     */
    @Schema(title = "默认宽度", description = "筛选控件默认占用的宽度档位，取值范围为 1 到 4，默认为 2。", example = "2")
    private Integer basicBarWidth = SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH;

    /**
     * 基础筛选栏最大宽度档位
     */
    @Schema(title = "最大宽度", description = "筛选控件允许使用的最大宽度档位，不能小于默认宽度。", example = "3")
    private Integer basicBarMaxWidth = SysTableFilterField.DEFAULT_BASIC_BAR_WIDTH;

    /**
     * 默认筛选值；允许为空，初始条件仍可由用户进入页面后填写
     */
    @Schema(title = "默认筛选值", description = "筛选字段首次使用时带入的默认值。")
    private Object defaultValue;

    /**
     * 配置列表展示顺序
     */
    @Min(value = 0, message = "{system.table-filter.validation.display-order.min}")
    @Schema(title = "展示顺序", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "10")
    private Integer displayOrder = 0;

    /**
     * 提交位置；空着就按 QueryDTO 目录的默认值写
     */
    @Schema(title = "提交位置", description = "筛选值提交给后端时所在的请求位置。", example = "FILTER")
    private FilterSubmitTarget submitTarget;
}
