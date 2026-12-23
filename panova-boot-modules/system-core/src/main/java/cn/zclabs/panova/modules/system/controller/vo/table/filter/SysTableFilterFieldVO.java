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

package cn.zclabs.panova.modules.system.controller.vo.table.filter;

import cn.zclabs.panova.common.core.BaseVO;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.modules.system.domain.constants.SystemTableKeys;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import lombok.experimental.SuperBuilder;

import java.io.Serial;
import java.util.List;

/**
 * 平台配置页使用的筛选字段记录
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Getter
@Setter
@SuperBuilder
@NoArgsConstructor
@Schema(title = "筛选字段配置", description = "表格筛选字段的展示、操作符和提交规则。")
public class SysTableFilterFieldVO extends BaseVO {

    /**
     * 序列化版本号
     */
    @Serial
    private static final long serialVersionUID = -6193097074768011388L;

    /**
     * 表格标识
     */
    @Schema(title = "表格标识", description = "用于区分业务表格的稳定标识。", example = SystemTableKeys.PLATFORM_USER)
    private String tableKey;

    /**
     * 候选字段标识
     */
    @Schema(title = "候选字段标识", description = "代码中登记的候选筛选字段标识。", example = "account")
    private String fieldKey;

    /**
     * 页面展示名称
     */
    @Schema(title = "页面展示名称", description = "筛选字段在页面上显示的名称。", example = "账号")
    private String fieldName;

    /**
     * 国际化资源键
     */
    @Schema(title = "国际化资源键", description = "用于读取字段多语言文案的资源键。", example = "fields.account")
    private String i18nKey;

    /**
     * 值编辑类型
     */
    @Schema(title = "值编辑类型", description = "前端编辑筛选值时使用的控件类型。", example = "TEXT")
    private String valueKind;

    /**
     * 允许使用的操作符
     */
    @Schema(title = "允许使用的操作符", description = "该筛选字段允许选择的操作符集合。")
    private List<FilterOperator> allowedOperators;

    /**
     * 新增规则时使用的默认操作符
     */
    @Schema(title = "默认操作符", description = "筛选字段首次使用时默认选中的操作符。", example = "CONTAINS")
    private FilterOperator defaultOperator;

    /**
     * 选项来源类型
     */
    @Schema(title = "选项来源类型", description = "筛选选项的数据来源类型。", example = "NONE")
    private String valueSource;

    /**
     * 字典编码
     */
    @Schema(title = "选项来源编码", description = "用于读取筛选选项的数据源编码。", example = "common_status")
    private String valueSourceKey;

    /**
     * 是否开放为筛选条件
     */
    @Schema(title = "筛选启停", description = "筛选启停：0 表示否，1 表示是。", example = "1")
    private Integer filterActive;

    /**
     * 基础筛选栏是否默认展示
     */
    @Schema(title = "默认展示", description = "默认展示：0 表示否，1 表示是。", example = "1")
    private Integer basicBarVisible;

    /**
     * 基础筛选栏是否不可移除
     */
    @Schema(title = "固定字段", description = "固定字段：0 表示否，1 表示是。", example = "0")
    private Integer basicBarPinned;

    /**
     * 是否必须提供查询条件
     */
    @Schema(title = "必备查询", description = "查询时是否必须为该字段提供条件：0 表示否，1 表示是。", example = "0")
    private Integer queryRequired;

    /**
     * 基础筛选栏默认宽度档位
     */
    @Schema(title = "默认宽度", description = "筛选控件在页面上默认占用的宽度档位。", example = "1")
    private Integer basicBarWidth;

    /**
     * 基础筛选栏最大宽度档位
     */
    @Schema(title = "最大宽度", description = "筛选控件在页面上允许使用的最大宽度档位。", example = "3")
    private Integer basicBarMaxWidth;

    /**
     * 默认筛选值
     */
    @Schema(title = "默认筛选值", description = "筛选字段首次使用时带入的默认值。")
    private Object defaultValue;

    /**
     * 配置列表展示顺序
     */
    @Schema(title = "展示顺序", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "10")
    private Integer displayOrder;

    /**
     * 提交位置：FILTER / QUERY
     */
    @Schema(title = "提交位置", description = "筛选值提交给后端时所在的请求位置。", example = "FILTER")
    private String submitTarget;
}
