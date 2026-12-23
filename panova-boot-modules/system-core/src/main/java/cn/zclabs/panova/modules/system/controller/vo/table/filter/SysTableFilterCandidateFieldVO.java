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
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Builder;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * 单个页面的候选筛选字段，不包含物理列信息
 *
 * @param fieldKey                字段标识
 * @param label                   默认展示名称
 * @param i18nKey                 默认国际化资源键
 * @param valueKind               无选项来源时的值编辑类型
 * @param allowedOperators        后端允许的最大操作符集合
 * @param defaultOperator         推荐默认操作符
 * @param valueSourceTypes        允许配置的选项来源类型
 * @param valueSourceKey          代码推荐的字典编码
 * @param submitTarget            提交位置
 * @param queryProperty           查询参数属性名
 * @param emptyQueryValue         清空后写入请求体的值
 * @param recommendedDefaultValue 首次启用时的推荐默认值
 * @param basicBarVisible         代码推荐是否默认展示
 * @param basicBarPinned          代码推荐是否固定
 * @param queryRequired           代码推荐是否为必备查询
 * @param basicBarWidth           代码推荐默认宽度
 * @param basicBarMaxWidth        代码推荐最大宽度
 * @param invalidReason           候选目录不匹配当前代码登记的原因
 * @param configuration           已有配置；未配置时为 {@code null}
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Builder
@Schema(title = "高级筛选候选字段", description = "代码中登记且可以启用为高级筛选的字段。")
public record SysTableFilterCandidateFieldVO(
    @Schema(title = "字段标识", description = "用于区分表格字段的稳定标识。", example = "account") String fieldKey,
    @Schema(title = "默认展示名称", description = "用于展示和识别默认展示的名称。", example = "account") String label,
    @Schema(title = "默认国际化资源键", description = "代码为候选筛选字段登记的默认多语言资源键。", example = "fields.account") String i18nKey,
    @Schema(title = "值编辑类型", description = "前端编辑筛选值时使用的控件类型。", example = "TEXT") FilterValueKind valueKind,
    @Schema(title = "最大操作符集合", description = "候选筛选字段在代码中允许使用的全部操作符。") List<FilterOperator> allowedOperators,
    @Schema(title = "推荐默认操作符", description = "代码为候选筛选字段建议的默认操作符。", example = "CONTAINS") FilterOperator defaultOperator,
    @Schema(title = "允许的选项来源类型", description = "该字段可以使用的筛选选项来源类型。") List<FilterOptionType> valueSourceTypes,
    @Schema(title = "推荐的选项来源编码", description = "用于识别推荐的选项来源的业务编码。") String valueSourceKey,
    @Schema(title = "提交位置", description = "筛选值提交给后端时所在的请求位置。", example = "FILTER") FilterSubmitTarget submitTarget,
    @Schema(title = "查询参数属性名", description = "筛选值写入查询参数时使用的属性名。") String queryProperty,
    @Schema(title = "清空后写入请求体的值", description = "用户清空筛选项后写入请求体的值。") String emptyQueryValue,
    @Schema(title = "首次启用时的推荐默认值", description = "候选筛选字段首次启用时建议带入的默认值。") Object recommendedDefaultValue,
    @Schema(title = "是否默认展示", description = "该字段首次启用时是否默认显示在基础筛选栏中。", example = "true") boolean basicBarVisible,
    @Schema(title = "是否固定字段", description = "该字段是否固定在基础筛选栏中。", example = "false") boolean basicBarPinned,
    @Schema(title = "必备查询", description = "首次启用时是否必须为该字段提供查询条件。", example = "false") boolean queryRequired,
    @Schema(title = "推荐默认宽度", description = "代码为候选筛选字段建议的默认宽度档位。", example = "1") int basicBarWidth,
    @Schema(title = "推荐最大宽度", description = "代码为候选筛选字段建议的最大宽度档位。", example = "3") int basicBarMaxWidth,
    @Schema(title = "目录失效原因", description = "候选目录对不上当前代码登记的原因。") String invalidReason,
    @Schema(title = "已有配置", description = "候选筛选字段已经保存的配置；尚未配置时为空。") ConfigurationState configuration) implements Serializable {

    @Serial
    private static final long serialVersionUID = 917517397286497274L;

    /**
     * 候选字段对应的持久化配置，供当前表格设置入口直接编辑
     *
     * @param id               配置记录 ID
     * @param version          乐观锁版本
     * @param fieldName        页面展示名称
     * @param i18nKey          国际化资源键
     * @param allowedOperators 已开放操作符
     * @param defaultOperator  默认操作符
     * @param valueSource      选项来源类型
     * @param valueSourceKey   字典编码
     * @param filterActive     筛选启停
     * @param basicBarVisible  是否默认展示
     * @param basicBarPinned   是否固定
     * @param queryRequired    是否为必备查询
     * @param basicBarWidth    默认宽度
     * @param basicBarMaxWidth 最大宽度
     * @param defaultValue     默认筛选值
     * @param displayOrder     展示顺序
     * @param submitTarget     提交位置
     * @param valid            配置是否仍与当前候选一致
     * @param invalidReason    配置不匹配当前代码登记的原因
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    @Schema(name = "SysTableFilterCandidateFieldVO.ConfigurationState", title = "候选字段配置状态", description = "候选筛选字段与已有配置的匹配状态。")
    @Builder
    public record ConfigurationState(
        @Schema(title = "配置记录 ID", description = "用于标识配置记录的唯一编号。", example = "2100000000000001001") Long id,
        @Schema(title = "乐观锁版本", description = "当前记录的乐观锁版本号，用于识别并发修改。", example = "0") Integer version,
        @Schema(title = "页面展示名称", description = "筛选字段在页面上显示的名称。", example = "账号") String fieldName,
        @Schema(title = "国际化资源键", description = "用于读取字段多语言文案的资源键。") String i18nKey,
        @Schema(title = "已开放操作符", description = "该筛选字段当前实际开放的操作符集合。") List<FilterOperator> allowedOperators,
        @Schema(title = "默认操作符", description = "筛选字段首次使用时默认选中的操作符。") FilterOperator defaultOperator,
        @Schema(title = "选项来源类型", description = "筛选选项的数据来源类型。") FilterOptionType valueSource,
        @Schema(title = "选项来源编码", description = "用于读取筛选选项的数据源编码。") String valueSourceKey,
        @Schema(title = "筛选启停", description = "筛选启停：0 表示否，1 表示是。", example = "1") Integer filterActive,
        @Schema(title = "默认展示", description = "默认展示：0 表示否，1 表示是。", example = "1") Integer basicBarVisible,
        @Schema(title = "固定字段", description = "固定字段：0 表示否，1 表示是。", example = "0") Integer basicBarPinned,
        @Schema(title = "必备查询", description = "必备查询：0 表示否，1 表示是。", example = "0") Integer queryRequired,
        @Schema(title = "默认宽度", description = "筛选控件在页面上默认占用的宽度档位。", example = "1") Integer basicBarWidth,
        @Schema(title = "最大宽度", description = "筛选控件在页面上允许使用的最大宽度档位。", example = "3") Integer basicBarMaxWidth,
        @Schema(title = "默认筛选值", description = "筛选字段首次使用时带入的默认值。") Object defaultValue,
        @Schema(title = "展示顺序", description = "控制同级数据的展示顺序，数值越小越靠前。", example = "10") Integer displayOrder,
        @Schema(title = "提交位置", description = "筛选值提交给后端时所在的请求位置。", example = "FILTER") FilterSubmitTarget submitTarget,
        @Schema(title = "配置状态", description = "接口返回的配置是否仍然有效。", example = "true") boolean valid,
        @Schema(title = "配置失效原因", description = "说明该配置为什么无法与当前代码登记的能力匹配。") String invalidReason) implements Serializable {

        @Serial
        private static final long serialVersionUID = -1152408475488566373L;

    }
}
