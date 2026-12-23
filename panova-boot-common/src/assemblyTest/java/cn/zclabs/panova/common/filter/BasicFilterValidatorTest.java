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

package cn.zclabs.panova.common.filter;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * 基础筛选先校验根逻辑，再校验子节点形状
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
class BasicFilterValidatorTest {

    @Test
    void checksRootLogicAndNestedGroups() {
        FilterExpression.Group root = new FilterExpression.Group();
        root.setLogic(FilterExpression.Logic.OR);
        assertEquals(BasicFilterValidator.Violation.ROOT_NOT_AND, BasicFilterValidator.check(root));

        root.setLogic(FilterExpression.Logic.AND);
        root.setChildren(List.of(new FilterExpression.Group()));
        assertEquals(BasicFilterValidator.Violation.NESTED_GROUP, BasicFilterValidator.check(root));

        root.setChildren(List.of(new FilterExpression.Rule()));
        assertEquals(BasicFilterValidator.Violation.NONE, BasicFilterValidator.check(root));
    }
}
