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
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 筛选字段技术规则：操作符、布局、选项形状、列映射
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class TableFilterFieldValidatorTest {

    @Test
    void rejectsInvalidLayoutAndOperatorRange() {
        assertTrue(TableFilterFieldValidator.isInvalidLayoutSpan(3, 2));
        assertFalse(TableFilterFieldValidator.isInvalidLayoutSpan(1, 2));
        assertTrue(TableFilterFieldValidator.operatorsOutOfRange(
            List.of(FilterOperator.EQ), List.of(FilterOperator.EQ, FilterOperator.CONTAINS)));
        assertTrue(TableFilterFieldValidator.defaultOperatorOutOfRange(List.of(FilterOperator.EQ), FilterOperator.CONTAINS));
        assertFalse(TableFilterFieldValidator.defaultOperatorOutOfRange(List.of(FilterOperator.EQ), FilterOperator.EQ));
    }

    @Test
    void rejectsInvalidOptionShapeAndMissingProperty() {
        assertTrue(TableFilterFieldValidator.isInvalidOptionShape(FilterOptionType.NONE, "status"));
        assertTrue(TableFilterFieldValidator.isInvalidOptionShape(FilterOptionType.DICT, null));
        assertTrue(TableFilterFieldValidator.isInvalidOptionShape(FilterOptionType.DICT, "a/b"));
        assertFalse(TableFilterFieldValidator.isInvalidOptionShape(FilterOptionType.DICT, "status"));
        assertTrue(TableFilterFieldValidator.queryMissingProperty(FilterSubmitTarget.QUERY, null));
        assertTrue(TableFilterFieldValidator.isInvalidCatalog(FilterFieldDefinition.builder()
            .layoutSpan(3)
            .layoutSpanMax(2)
            .build()));
    }
}
