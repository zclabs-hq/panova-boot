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

import cn.zclabs.panova.common.util.CollectionUtils;

import java.util.List;

/**
 * 分开保存编译得到的 SQL 条件和参数，不自行校验标记数量、SQL 语法或授权语义
 * 参数列表复制为不可变列表，数组等参数对象不做深复制
 *
 * @param sql    不含 WHERE 的条件文本
 * @param params 按编译器约定的参数标记编号排列的值，不要求与最终 JDBC 问号出现顺序相同
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public record SqlCondition(String sql, List<Object> params) {

    /**
     * 无行可见条件，编译失败、范围缺失或授权条件无效时使用
     */
    public static final String NO_ROWS_SQL = "1 = 0";

    /**
     * 恒真条件，只表示没有额外条件，不表示关闭租户隔离或其他权限限制
     */
    public static final String ALL_ROWS_SQL = "1 = 1";

    /**
     * 无行可见条件的共享实例
     */
    private static final SqlCondition NO_ROWS_CONDITION = new SqlCondition(NO_ROWS_SQL, List.of());

    /**
     * 不收窄结果条件的共享实例
     */
    private static final SqlCondition ALL_ROWS_CONDITION = new SqlCondition(ALL_ROWS_SQL, List.of());

    /**
     * 复制参数列表，空引用按空列表处理，不对 SQL 或参数对象内容另行验证
     *
     * @param sql    SQL 条件
     * @param params 条件参数
     */
    public SqlCondition {
        params = CollectionUtils.copyList(params);
    }

    /**
     * 返回恒假的条件
     *
     * @return {@link SqlCondition} {@code 1 = 0}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static SqlCondition noRows() {
        return NO_ROWS_CONDITION;
    }

    /**
     * 返回恒真的条件
     *
     * @return {@link SqlCondition} {@code 1 = 1}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public static SqlCondition allRows() {
        return ALL_ROWS_CONDITION;
    }

    /**
     * 判断当前条件是否表示无行可见
     *
     * @return {@code boolean} SQL 为 {@code 1 = 0} 且没有参数时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public boolean isNoRows() {
        return NO_ROWS_SQL.equals(sql) && params.isEmpty();
    }

    /**
     * 判断当前条件是否不再收窄结果
     *
     * @return {@code boolean} SQL 为 {@code 1 = 1} 且没有参数时返回 {@code true}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    public boolean isAllRows() {
        return ALL_ROWS_SQL.equals(sql) && params.isEmpty();
    }
}
