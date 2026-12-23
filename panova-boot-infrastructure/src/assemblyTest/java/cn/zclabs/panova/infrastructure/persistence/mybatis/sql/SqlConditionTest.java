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

package cn.zclabs.panova.infrastructure.persistence.mybatis.sql;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * SQL 条件的固定状态与共享实例测试
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-18
 */
class SqlConditionTest {

    @Test
    void fixedConditionsReuseSharedInstances() {
        assertSame(SqlCondition.noRows(), SqlCondition.noRows());
        assertSame(SqlCondition.allRows(), SqlCondition.allRows());
    }

    @Test
    void identifiesFixedAndParameterizedConditions() {
        assertTrue(SqlCondition.noRows().isNoRows());
        assertTrue(SqlCondition.allRows().isAllRows());

        SqlCondition condition = new SqlCondition("order_id = __panova_condition_0__", List.of(1L));
        assertFalse(condition.isNoRows());
        assertFalse(condition.isAllRows());
    }
}
