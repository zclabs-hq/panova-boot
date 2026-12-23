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

import cn.zclabs.panova.common.filter.FilterOptionType;
import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import cn.zclabs.panova.common.filter.FilterValueKind;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import lombok.Builder;

/**
 * 校验通过后的字段来源快照，用于服务端覆盖技术属性
 *
 * @param scalarType     服务端标量类型
 * @param valueKind      值编辑类型
 * @param valueSource    选项来源类型
 * @param valueSourceKey 字典编码
 * @param submitTarget   提交位置
 * @param defaultLabel   默认展示名称
 * @param defaultI18nKey 默认国际化资源键
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-06
 */
@Builder
public record ValidatedFilterFieldSource(FilterScalarType scalarType, FilterValueKind valueKind,
                                         FilterOptionType valueSource, String valueSourceKey,
                                         FilterSubmitTarget submitTarget, String defaultLabel,
                                         String defaultI18nKey) {
}
