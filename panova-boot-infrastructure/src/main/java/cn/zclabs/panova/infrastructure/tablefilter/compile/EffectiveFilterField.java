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

package cn.zclabs.panova.infrastructure.tablefilter.compile;

import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import lombok.Builder;

import java.util.List;

/**
 * 编译器使用的生效字段配置，包括筛选字段和普通查询参数
 *
 * @param spec          服务端目录中的字段能力
 * @param operators     当前配置开放的操作符
 * @param submitTarget  当前生效的提交位置
 * @param queryRequired 查询时是否必须提供该字段条件
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Builder
public record EffectiveFilterField(FilterFieldDefinition spec, List<FilterOperator> operators,
                                   FilterSubmitTarget submitTarget, boolean queryRequired) {

    /**
     * 值写在分页请求体上，不进筛选 SQL
     *
     * @return {@code boolean} 是否走 QUERY
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public boolean isQueryParam() {
        return submitTarget == FilterSubmitTarget.QUERY;
    }

    /**
     * 值转换用的类型
     *
     * @return {@link FilterScalarType} 标量类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public FilterScalarType scalarType() {
        return spec.scalarType();
    }
}
