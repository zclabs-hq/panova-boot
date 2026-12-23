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

import cn.zclabs.panova.common.filter.FilterSubmitTarget;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 字段布局和提交位置规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class FilterFieldDefinitionTest {

    @Test
    void queryParameterFieldUsesRequestBody() {
        FilterFieldDefinition field = FilterFieldDefinition.builder()
            .fieldKey("manualCondition")
            .submitTarget(FilterSubmitTarget.QUERY)
            .build();
        assertTrue(field.usesQueryParam());
    }

    @Test
    void layoutSpanOutsideOneToFourIsInvalid() {
        assertTrue(FilterFieldDefinition.isInvalidLayoutSpan(0));
        assertTrue(FilterFieldDefinition.isInvalidLayoutSpan(5));
        assertFalse(FilterFieldDefinition.isInvalidLayoutSpan(1));
        assertFalse(FilterFieldDefinition.isInvalidLayoutSpan(4));
    }
}
