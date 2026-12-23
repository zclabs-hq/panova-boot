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

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import com.fasterxml.jackson.annotation.JsonInclude;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 页面初始化时发给前端的筛选字段
 *
 * @param fieldKey         字段标识
 * @param label            页面展示名称
 * @param i18nKey          国际化资源键
 * @param valueKind        值编辑类型
 * @param allowedOperators 允许使用的操作符
 * @param defaultOperator  默认操作符
 * @param sortable         是否允许作为服务端排序字段
 * @param basicBarVisible  是否在基础筛选栏默认展示
 * @param basicBarPinned   是否不可从基础筛选栏移除
 * @param queryRequired    是否必须提供查询条件
 * @param basicBarWidth    基础筛选默认宽度档位
 * @param basicBarMaxWidth 基础筛选最大宽度档位
 * @param defaultValue     默认筛选值
 * @param valueSource      选项来源类型
 * @param valueSourceKey   字典编码
 * @param submitTarget     提交位置：FILTER 进表达式，QUERY 进请求体
 * @param queryProperty    查询参数在分页 DTO 上的属性名
 * @param emptyQueryValue  查询参数控件清空后写入请求体的值
 * @param options          选项来源为 FIXED 时字段自带的选项值，名称由前端按协议值翻译
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Schema(title = "筛选运行时字段", description = "前端渲染筛选控件和提交查询时使用的字段配置。")
@Builder
public record SysTableFilterInitFieldVO(
    @Schema(title = "字段标识", description = "用于区分表格字段的稳定标识。", example = "account") String fieldKey,
    @Schema(title = "页面展示名称", description = "筛选字段在页面上显示的名称。", example = "账号") String label,
    @Schema(title = "国际化资源键", description = "用于读取字段多语言文案的资源键。", example = "fields.account") String i18nKey,
    @Schema(title = "值编辑类型", description = "前端编辑筛选值时使用的控件类型。", example = "TEXT") FilterValueKind valueKind,
    @Schema(title = "允许使用的操作符", description = "该筛选字段允许选择的操作符集合。") List<FilterOperator> allowedOperators,
    @Schema(title = "默认操作符", description = "筛选字段首次使用时默认选中的操作符。", example = "CONTAINS") FilterOperator defaultOperator,
    @Schema(title = "是否允许作为服务端排序字段", description = "该字段是否允许参与服务端排序。", example = "true") boolean sortable,
    @Schema(title = "是否在基础筛选栏默认展示", description = "该字段是否默认显示在基础筛选栏中。", example = "true") boolean basicBarVisible,
    @Schema(title = "是否不可从基础筛选栏移除", description = "字段启用后是否必须保留在基础筛选栏中。", example = "false") boolean basicBarPinned,
    @Schema(title = "必备查询", description = "查询时是否必须为该字段提供条件。", example = "false") boolean queryRequired,
    @Schema(title = "默认宽度档位", description = "筛选控件默认占用的宽度档位。", example = "1") int basicBarWidth,
    @Schema(title = "最大宽度档位", description = "筛选控件允许使用的最大宽度档位。", example = "3") int basicBarMaxWidth,
    @Schema(title = "默认筛选值", description = "筛选字段首次使用时带入的默认值。") Object defaultValue,
    @Schema(title = "选项来源类型", description = "筛选选项的数据来源类型。", example = "DICT") String valueSource,
    @Schema(title = "选项来源编码", description = "用于读取筛选选项的数据源编码。", example = "common_status") String valueSourceKey,
    @Schema(title = "提交位置", description = "筛选值提交给后端时所在的请求位置。", example = "FILTER") FilterSubmitTarget submitTarget,
    @Schema(title = "查询参数属性名", description = "筛选值写入查询参数时使用的属性名。", example = "scope") String queryProperty,
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @Schema(title = "清空后写入请求体的值", description = "用户清空筛选项后写入请求体的值。", example = "ALL") String emptyQueryValue,
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    @Schema(title = "固定选项", description = "选项来源为 FIXED 时字段自带的选项值，名称由前端按协议值翻译。", example = "[\"ORG\"]") List<String> options) implements Serializable {

    @Serial
    private static final long serialVersionUID = 1935968800004812762L;

}
