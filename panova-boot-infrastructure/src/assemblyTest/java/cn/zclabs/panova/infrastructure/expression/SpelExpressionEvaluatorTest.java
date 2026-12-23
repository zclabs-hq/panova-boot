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

package cn.zclabs.panova.infrastructure.expression;

import org.junit.jupiter.api.Test;
import org.springframework.expression.ParseException;

import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * 验证表达式求值不依赖 AOP 或 Web 上下文，并保留空值和异常语义
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-14
 */
class SpelExpressionEvaluatorTest {

    @Test
    void evaluatesCallerVariablesWithoutSharingContextBetweenCalls() {
        assertEquals("account:admin", SpelExpressionEvaluator.evaluate("'account:' + #account", Map.of("account", "admin")));
        assertEquals("null", SpelExpressionEvaluator.evaluate("#account", Map.of()));
        assertEquals("3", SpelExpressionEvaluator.evaluate("1 + 2", Map.of()));
    }

    @Test
    void preservesNullResultAsString() {
        Map<String, Object> variables = new HashMap<>();
        variables.put("account", null);
        assertEquals("null", SpelExpressionEvaluator.evaluate("#account", variables));
    }

    @Test
    void propagatesInvalidExpression() {
        assertThrows(ParseException.class, () -> SpelExpressionEvaluator.evaluate("(", Map.of()));
    }
}
