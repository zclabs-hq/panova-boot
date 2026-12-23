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

package cn.zclabs.panova.common.enums;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * 数据范围类型分类契约，防止前后端支持矩阵因新增枚举值发生漂移
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-02-22
 */
class DataScopeTypeTest {

    /**
     * 通过组织、部门或用户结构计算范围的数据权限类型
     */
    private static final Set<DataScopeType> STRUCTURAL_TYPES = Set.of(
        DataScopeType.ORG,
        DataScopeType.ORG_AND_CHILD,
        DataScopeType.CHILD_ORG,
        DataScopeType.DEPT,
        DataScopeType.DEPT_AND_CHILD,
        DataScopeType.MANAGED_DEPT_AND_CHILD,
        DataScopeType.SELF,
        DataScopeType.SELF_AND_CHILD_ORG
    );

    @Test
    void filterCapabilityMatchesStructuralAndCustomFilterContract() {
        for (DataScopeType type : DataScopeType.values()) {
            boolean expected = STRUCTURAL_TYPES.contains(type) || type == DataScopeType.CUSTOM_FILTER;
            assertEquals(expected, type.allowsFilter(), type.name());
            assertEquals(STRUCTURAL_TYPES.contains(type), type.isStructural(), type.name());
        }
    }

    @Test
    void unknownCodeIncludesBlankAndUnrecognizedValues() {
        assertTrue(DataScopeType.isUnknownCode(null));
        assertTrue(DataScopeType.isUnknownCode(" "));
        assertTrue(DataScopeType.isUnknownCode("UNKNOWN_SCOPE"));
        assertFalse(DataScopeType.isUnknownCode("ALL"));
    }
}
