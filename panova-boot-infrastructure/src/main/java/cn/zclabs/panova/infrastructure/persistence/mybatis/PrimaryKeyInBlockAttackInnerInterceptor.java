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

package cn.zclabs.panova.infrastructure.persistence.mybatis;

import com.baomidou.mybatisplus.core.metadata.TableInfo;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.inner.BlockAttackInnerInterceptor;
import net.sf.jsqlparser.expression.BooleanValue;
import net.sf.jsqlparser.expression.Expression;
import net.sf.jsqlparser.expression.JdbcParameter;
import net.sf.jsqlparser.expression.LongValue;
import net.sf.jsqlparser.expression.operators.conditional.AndExpression;
import net.sf.jsqlparser.expression.operators.conditional.OrExpression;
import net.sf.jsqlparser.expression.operators.relational.ExpressionList;
import net.sf.jsqlparser.expression.operators.relational.InExpression;
import net.sf.jsqlparser.expression.operators.relational.ParenthesedExpressionList;
import net.sf.jsqlparser.schema.Column;
import net.sf.jsqlparser.schema.Table;
import org.apache.commons.lang3.StringUtils;

import java.util.Objects;

/**
 * 检查逻辑删除表的批量写入，只有明确列出主键值的 IN 条件才能单独限定写入范围
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-01-17
 */
public class PrimaryKeyInBlockAttackInnerInterceptor extends BlockAttackInnerInterceptor {

    @Override
    protected void checkWhere(Table table, Expression where, String message) {
        TableInfo tableInfo = TableInfoHelper.getTableInfo(getSchemaNameDotName(table));
        Expression checked = tableInfo != null && tableInfo.isWithLogicDelete()
            ? normalizePrimaryKeyIn(where, tableInfo.getKeyColumn()) : where;
        // 保留目标表的别名，父类才能识别 m.deleted = 0 这样的逻辑删除条件
        super.checkWhere(table, checked, message);
    }

    /**
     * 对没有表名前缀的主键 IN 和 NOT IN 条件做补充检查
     *
     * @param expression 待检查的条件
     * @param primaryKey 表元数据中的主键列
     * @return {@link Expression} 检查用表达式，原 SQL 的语法树不变
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private Expression normalizePrimaryKeyIn(Expression expression, String primaryKey) {
        if (expression instanceof InExpression in
            && in.getLeftExpression() instanceof Column column
            && Objects.equals(column.getColumnName(), primaryKey)
            && (column.getTable() == null || StringUtils.isBlank(column.getTable().getName()))
            && (in.isNot() || !isBoundValueList(in.getRightExpression()))) {
            // 这类条件没有明确指定要写入的主键，检查时用 TRUE 代替它，再看其余条件能否限定范围
            return new BooleanValue(true);
        }
        // 在检查副本中保留 AND、OR 和括号的组合关系，实际执行的 SQL 仍使用原表达式
        if (expression instanceof AndExpression and) {
            return new AndExpression(normalizePrimaryKeyIn(and.getLeftExpression(), primaryKey),
                normalizePrimaryKeyIn(and.getRightExpression(), primaryKey));
        }
        if (expression instanceof OrExpression or) {
            return new OrExpression(normalizePrimaryKeyIn(or.getLeftExpression(), primaryKey),
                normalizePrimaryKeyIn(or.getRightExpression(), primaryKey));
        }
        if (expression instanceof ParenthesedExpressionList<?> group && group.size() == 1) {
            return new ParenthesedExpressionList<>(normalizePrimaryKeyIn(group.getFirst(), primaryKey));
        }
        return expression;
    }

    /**
     * 仅接受非空的绑定参数或整数主键集合，避免将列引用等恒真表达式当成主键限制
     *
     * @param expression IN 的右侧表达式
     * @return {@code boolean} 是否为有限主键值集合
     * @author payne.zhuang
     * @since 1.0.0 - 2026-01-17
     */
    private boolean isBoundValueList(Expression expression) {
        // 每个占位符只绑定一个值，列引用的值则取决于当前行
        return expression instanceof ExpressionList<?> values && !values.isEmpty()
            && values.stream().allMatch(value -> value instanceof JdbcParameter || value instanceof LongValue);
    }
}
