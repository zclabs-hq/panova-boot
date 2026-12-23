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

import org.springframework.expression.ExpressionParser;
import org.springframework.expression.spel.standard.SpelExpressionParser;
import org.springframework.expression.spel.support.StandardEvaluationContext;

import java.util.Map;
import java.util.Objects;

/**
 * 使用调用方提供的变量计算 SpEL，不自行读取 AOP 或 Web 请求上下文
 * <p>
 * 使用标准 SpEL 求值上下文，不限制表达式能力；表达式须来自受信任的应用声明，不能直接接受用户输入
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
public final class SpelExpressionEvaluator {

    /**
     * 解析引用上下文变量的 SpEL 表达式
     */
    private static final ExpressionParser PARSER = new SpelExpressionParser();

    /**
     * 私有构造器
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private SpelExpressionEvaluator() {
    }

    /**
     * 计算受信任的 SpEL 表达式，将求值结果转换为字符串，空结果返回字符串 null
     * 表达式解析或求值异常直接传播，不以空字符串替代失败结果
     *
     * @param expression 表达式
     * @param variables  调用方提供的变量
     * @return {@link String} 解析后的字符串
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public static String evaluate(String expression, Map<String, Object> variables) {
        StandardEvaluationContext context = new StandardEvaluationContext();
        context.setVariables(variables);
        Object value = PARSER.parseExpression(expression).getValue(context);
        return Objects.toString(value);
    }
}
