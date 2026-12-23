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

package cn.zclabs.panova.modules.system.domain.model;

import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.util.FlagUtils;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.compile.EffectiveFilterField;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterFieldDefinition;
import cn.zclabs.panova.modules.system.controller.vo.table.filter.SysTableFilterFieldVO;
import lombok.Builder;

/**
 * 库里的配置叠上 QueryDTO 目录后的字段
 *
 * @param config       库里的配置
 * @param spec         QueryDTO 扫出来的字段
 * @param submitTarget 库里的提交位置
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Builder
public record MatchedFilterField(SysTableFilterFieldVO config, FilterFieldDefinition spec,
                                 FilterSubmitTarget submitTarget) {

    /**
     * 交给编译器的字段定义
     *
     * @return {@link EffectiveFilterField} 运行时字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public EffectiveFilterField toRuntimeField() {
        return EffectiveFilterField.builder()
            .spec(spec)
            .operators(config.getAllowedOperators())
            .queryRequired(FlagUtils.isTrue(config.getQueryRequired()))
            .submitTarget(submitTarget)
            .build();
    }

    /**
     * 返回值转换时使用的服务端标量类型
     *
     * @return {@link FilterScalarType} 标量类型
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-06
     */
    public FilterScalarType scalarType() {
        return spec.scalarType();
    }
}
