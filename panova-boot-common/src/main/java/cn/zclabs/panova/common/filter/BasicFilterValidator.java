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

/**
 * 检查基础筛选的表达式形状，基础筛选只允许根 AND 分组和扁平规则
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-07
 */
public final class BasicFilterValidator {

    private BasicFilterValidator() {
    }

    /**
     * 按根逻辑、子节点形状的顺序检查基础筛选
     *
     * @param filter 待检查的根分组
     * @return {@link Violation} 首个违反的规则
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public static Violation check(FilterExpression.Group filter) {
        if (filter.getLogic() != FilterExpression.Logic.AND) {
            return Violation.ROOT_NOT_AND;
        }
        return filter.isFlatRules() ? Violation.NONE : Violation.NESTED_GROUP;
    }

    /**
     * 基础筛选表达式的形状问题
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-07
     */
    public enum Violation {
        /**
         * 表达式符合基础筛选要求
         */
        NONE,
        /**
         * 根分组不是 AND
         */
        ROOT_NOT_AND,
        /**
         * 根分组包含嵌套分组
         */
        NESTED_GROUP
    }
}
