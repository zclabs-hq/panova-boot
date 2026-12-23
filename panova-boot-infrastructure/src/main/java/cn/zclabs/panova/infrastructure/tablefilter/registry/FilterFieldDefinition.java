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

package cn.zclabs.panova.infrastructure.tablefilter.registry;

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldSource;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import lombok.Builder;

import java.util.List;

/**
 * 从 QueryDTO 或资源元数据生成的字段能力定义
 * <p>
 * 运行时配置只能在服务端目录范围内开放字段和操作符，不能新增任意 SQL 列
 *
 * @param fieldKey                逻辑字段标识
 * @param fieldName               默认展示名称
 * @param i18nKey                 国际化资源键
 * @param source                  字段来源
 * @param valueKind               客户端编辑类型
 * @param scalarType              服务端标量类型
 * @param operators               代码允许的最大操作符集合
 * @param defaultOperator         推荐默认操作符
 * @param optionType              选项来源
 * @param optionKey               字典编码
 * @param options                 选项来源为 FIXED 时字段自带的选项值
 * @param sortable                是否允许服务端排序
 * @param defaultVisible          基础筛选栏是否默认展示该字段控件
 * @param fixed                   是否不可从基础筛选栏移除
 * @param layoutSpan              基础筛选默认宽度档位，只允许 1 到 4
 * @param layoutSpanMax           基础筛选最大宽度档位，不得小于默认宽度
 * @param submitTarget            默认提交位置；仅补库行时写入，已有配置不覆盖
 * @param property                分页 QueryDTO 上的属性名
 * @param emptyQueryValue         查询参数控件清空后写入请求体的值
 * @param recommendedDefaultValue 首次启用配置时的推荐默认值
 * @param advancedFilterable      代码是否允许进入高级筛选
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Builder(toBuilder = true)
public record FilterFieldDefinition(String fieldKey, String fieldName, String i18nKey, FilterFieldSource source,
                                    FilterValueKind valueKind, FilterScalarType scalarType,
                                    List<FilterOperator> operators, FilterOperator defaultOperator,
                                    FilterOptionType optionType, String optionKey, List<String> options,
                                    boolean sortable, boolean defaultVisible, boolean fixed, int layoutSpan,
                                    int layoutSpanMax, FilterSubmitTarget submitTarget, String property,
                                    String emptyQueryValue, Object recommendedDefaultValue,
                                    boolean advancedFilterable) {

    /**
     * 判断该字段是否作为分页请求体参数提交
     *
     * @return {@code boolean} 默认提交位置为 QUERY 时为 true；运行时配置可另行覆盖提交位置
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public boolean usesQueryParam() {
        return submitTarget == FilterSubmitTarget.QUERY;
    }

    /**
     * 返回该字段允许配置的选项方式
     *
     * @return {@link List} 允许的选项方式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public List<FilterOptionType> allowedOptionTypes() {
        if (usesQueryParam() && optionType == FilterOptionType.DICT) {
            return List.of(FilterOptionType.DICT);
        }
        return List.of(FilterOptionType.NONE, FilterOptionType.DICT);
    }

    /**
     * 判断宽度档位是否超出允许范围
     *
     * @param span 宽度档位
     * @return {@code boolean} 小于 1 或大于 4 时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static boolean isInvalidLayoutSpan(int span) {
        return span < 1 || span > 4;
    }

    /**
     * 按值类型给出推荐的最大宽度档位
     *
     * @param valueKind 值编辑类型
     * @return {@code int} 推荐最大宽度
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public static int recommendedLayoutSpanMax(FilterValueKind valueKind) {
        return switch (valueKind) {
            case DATE, DATETIME -> 4;
            case TEXT, NUMBER -> 3;
            default -> 2;
        };
    }
}
