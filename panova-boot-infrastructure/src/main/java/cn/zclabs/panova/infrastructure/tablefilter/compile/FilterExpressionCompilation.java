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

package cn.zclabs.panova.infrastructure.tablefilter.compile;

import cn.zclabs.panova.common.constants.Chars;
import cn.zclabs.panova.common.context.UserContextHolder;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.FilterOperator;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlCondition;
import cn.zclabs.panova.infrastructure.persistence.mybatis.sql.SqlLikeUtils;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.jetbrains.annotations.PropertyKey;
import org.springframework.beans.factory.ObjectProvider;

import java.util.*;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

/**
 * 一次遍历 {@link FilterExpression.Group}，生成条件 SQL
 * <p>
 * 页面筛选和授权筛选共用分组、规则与操作符编译；列引用和参数标记由子类决定
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@Slf4j
abstract class FilterExpressionCompilation {

    /**
     * 当前表格标识或资源编码
     */
    protected final String tableKey;

    /**
     * 已开放的运行时字段
     */
    private final Map<String, EffectiveFilterField> fields;

    /**
     * 本次编译从头到尾用同一组上限
     */
    private final TableFilterLimits limits;

    /**
     * 视图校验模式允许 QUERY 规则留在根 AND 中，校验后不生成 SQL 条件
     */
    private final boolean persistQueryParams;

    /**
     * 已编译的规则数量
     */
    private int ruleCount;

    /**
     * 保存视图中已经出现的查询参数字段
     */
    private final Set<String> queryParamFields = new HashSet<>();

    /**
     * 固定本次编译的表格身份、字段、上限，以及是否保留查询参数字段
     *
     * @param tableKey           表格标识或资源编码
     * @param fields             本次可编译的字段
     * @param limits             本次编译使用的复杂度上限
     * @param persistQueryParams 保存视图时允许查询参数字段留在表达式里
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    FilterExpressionCompilation(String tableKey, Map<String, EffectiveFilterField> fields, TableFilterLimits limits,
                                boolean persistQueryParams) {
        this.tableKey = tableKey;
        this.fields = fields;
        this.limits = limits;
        this.persistQueryParams = persistQueryParams;
    }

    /**
     * 从非空根分组编译条件，根上没有子节点或有效条件时返回 {@link SqlCondition#ALL_ROWS_SQL}
     * 本实例保存规则计数和参数状态，只用于一次编译
     *
     * @param group 根分组
     * @return {@link String} 条件 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    String compileRoot(FilterExpression.Group group) {
        return compileGroup(group, "filter", 1, true);
    }

    /**
     * 保存一个参数并返回写进 SQL 的标记
     *
     * @param value 已转换为服务端类型的参数值
     * @return {@link String} 参数标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    protected abstract String bind(Object value);

    /**
     * 返回这条规则在 SQL 里使用的列引用
     * <p>
     * 页面编译返回字段占位符，授权编译返回当前语句的物理列
     *
     * @param fieldKey 字段标识
     * @param path     当前节点路径，列不可用时写入异常
     * @return {@link String} 列引用
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    protected abstract String column(String fieldKey, String path);

    /**
     * 按字段标识与标量类型返回 SQL 列引用，默认委托给 {@link #column(String, String)}
     * <p>
     * 页面编译对自定义 JSONB 字段覆盖本方法，生成参数化 JSON 键提取与类型转换表达式
     *
     * @param fieldKey 字段标识
     * @param type     字段标量类型
     * @param path     当前节点路径
     * @return {@link String} 列引用或类型转换表达式
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-05
     */
    protected String column(String fieldKey, FilterScalarType type, String path) {
        return column(fieldKey, path);
    }

    /**
     * 按列表顺序保存一组参数，并拼成逗号分隔的标记
     *
     * @param values 参数值列表
     * @return {@link String} 逗号分隔的参数标记
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String bindAll(List<?> values) {
        return values.stream().map(this::bind).collect(Collectors.joining(Chars.COMMA_SPACE));
    }

    /**
     * 递归编译筛选分组
     *
     * @param group 当前分组
     * @param path  当前节点路径
     * @param depth 当前嵌套层数
     * @param root  是否为根分组
     * @return {@link String} 分组对应的 SQL 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String compileGroup(FilterExpression.Group group, String path, int depth, boolean root) {
        // 1. 校验节点类型、嵌套深度和分组的匹配方式
        if (group.getNodeType() != FilterExpression.NodeType.GROUP) {
            throw invalid("table.filter.format.invalid", path);
        }
        if (depth > limits.maxDepth()) {
            throw invalid("table.filter.group.depth.max", path, limits.maxDepth());
        }
        if (group.getLogic() == null) {
            throw invalid("table.filter.group.match.required", path);
        }

        // 2. 根分组为空时不限制查询，嵌套的空分组视为未填写完整
        if (ObjectUtils.isEmpty(group.getChildren())) {
            if (root) {
                return SqlCondition.ALL_ROWS_SQL;
            }
            throw invalid("table.filter.group.incomplete", path);
        }
        boolean queryParamAllowed = root && group.getLogic() == FilterExpression.Logic.AND;

        // 3. 编译子节点后按 AND 或 OR 拼接
        List<String> children = IntStream.range(0, group.getChildren().size())
            .mapToObj(index -> compileChild(group.getChildren().get(index),
                "%s.children[%d]".formatted(path, index), depth, queryParamAllowed))
            .filter(Objects::nonNull)
            .toList();
        if (children.isEmpty()) {
            return root ? SqlCondition.ALL_ROWS_SQL : null;
        }
        String delimiter = group.getLogic() == FilterExpression.Logic.AND ? " AND " : " OR ";
        return String.join(delimiter, children);
    }

    /**
     * 编译分组中的一个子节点
     *
     * @param node              子节点
     * @param childPath         子节点路径
     * @param depth             当前分组层数
     * @param queryParamAllowed 当前节点是否允许使用查询参数字段
     * @return {@link String} SQL 条件；QUERY 或空值规则返回 {@code null}
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String compileChild(FilterExpression node, String childPath, int depth, boolean queryParamAllowed) {
        if (node instanceof FilterExpression.Group childGroup) {
            String compiled = compileGroup(childGroup, childPath, depth + 1, false);
            return compiled == null ? null : Chars.LEFT_PAREN + compiled + Chars.RIGHT_PAREN;
        }
        if (node instanceof FilterExpression.Rule rule) {
            return compileRule(rule, childPath, queryParamAllowed);
        }
        throw invalid("table.filter.node.format.invalid", childPath);
    }

    /**
     * 校验并编译单条筛选规则
     *
     * @param rule              筛选规则
     * @param path              当前节点路径
     * @param queryParamAllowed 当前节点是否允许使用查询参数字段
     * @return {@link String} 规则对应的 SQL 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String compileRule(FilterExpression.Rule rule, String path, boolean queryParamAllowed) {
        // 1. 校验节点类型、规则数量及必填项
        if (rule.getNodeType() != FilterExpression.NodeType.RULE) {
            throw invalid("table.filter.format.invalid", path);
        }
        ruleCount += 1;
        if (ruleCount > limits.maxRules()) {
            throw invalid("table.filter.rules.max", path, limits.maxRules());
        }
        if (StringUtils.isBlank(rule.getFieldKey()) || rule.getOperator() == null) {
            throw invalid("table.filter.rule.field-operator.required", path);
        }

        // 2. 确认字段已开放，并支持当前操作符
        EffectiveFilterField field = fields.get(rule.getFieldKey());
        if (field == null) {
            logRejection(tableKey, rule.getFieldKey(), "filter-field-unavailable");
            throw invalid("table.filter.rule.field.not-open", path);
        }
        if (!field.operators().contains(rule.getOperator())) {
            logRejection(tableKey, rule.getFieldKey(), "operator-not-allowed");
            throw invalid("table.filter.rule.operator.unsupported", path);
        }

        // 3. 校验查询参数规则，跳过未填写的条件，将其余值转成字段声明的类型
        if (field.isQueryParam()) {
            assertQueryParamRule(rule, path, queryParamAllowed);
        }
        if (TableFilterValueParser.isVacantValue(rule.getValue(), rule.getOperator())) {
            return null;
        }
        Object normalized = TableFilterValueParser.parse(rule.getValue(), rule.getOperator(),
            field.scalarType(), path, limits.maxMultiValues());
        if (field.isQueryParam()) {
            return null;
        }

        // 4. 列引用由具体编译器给出，页面是字段占位符，授权是当前 SQL 的物理列
        return compileCondition(rule.getFieldKey(), rule.getOperator(), normalized, field.scalarType(), path);
    }

    /**
     * 生成单条规则的 SQL 条件，列引用取自 {@link #column(String, String)}
     * <p>
     * 授权编译覆盖本方法，把当前用户变量换成 ID 后再生成条件
     *
     * @param fieldKey 字段标识
     * @param operator 筛选操作符
     * @param value    已转成服务端类型的筛选值
     * @param type     字段标量类型
     * @param path     当前节点路径，列不可用时写入异常
     * @return {@link String} 规则对应的 SQL 条件
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    protected String compileCondition(String fieldKey, FilterOperator operator, Object value,
                                      FilterScalarType type, String path) {
        return compileColumn(column(fieldKey, type, path), operator, value, type);
    }

    /**
     * 仅视图校验模式允许 QUERY 规则，且须是根 AND 的直接子节点，每个字段只能出现一次
     *
     * @param rule              筛选规则
     * @param path              当前节点路径
     * @param queryParamAllowed 当前节点是否允许使用查询参数字段
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private void assertQueryParamRule(FilterExpression.Rule rule, String path, boolean queryParamAllowed) {
        if (!persistQueryParams) {
            logRejection(tableKey, rule.getFieldKey(), "query-param-in-filter");
            throw invalid("table.filter.rule.submit.required", path);
        }
        if (!queryParamAllowed) {
            throw invalid("table.filter.rule.root-and-only", path);
        }
        if (!queryParamFields.add(rule.getFieldKey())) {
            throw invalid("table.filter.rule.duplicate", path);
        }
    }

    /**
     * 按操作符编译普通列条件
     *
     * @param column   已经确定的列引用
     * @param operator 筛选操作符
     * @param value    已转成服务端类型的筛选值
     * @param type     字段标量类型
     * @return {@link String} 列条件 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String compileColumn(String column, FilterOperator operator, Object value, FilterScalarType type) {
        // 列名已通过字段目录校验；所有值走绑定，LIKE 额外转义用户通配符
        return switch (operator) {
            case EQ -> column + " = " + bind(value);
            case NE -> column + " <> " + bind(value);
            case CONTAINS -> like(column, false, SqlLikeUtils.contains((String) value));
            case NOT_CONTAINS -> like(column, true, SqlLikeUtils.contains((String) value));
            case STARTS_WITH -> like(column, false, SqlLikeUtils.startsWith((String) value));
            case ENDS_WITH -> like(column, false, SqlLikeUtils.endsWith((String) value));
            case GT -> column + " > " + bind(value);
            case GTE -> column + " >= " + bind(value);
            case LT -> column + " < " + bind(value);
            case LTE -> column + " <= " + bind(value);
            case BETWEEN -> compileBetween(column, false, (TableFilterValueParser.RangeValue) value);
            case NOT_BETWEEN -> compileBetween(column, true, (TableFilterValueParser.RangeValue) value);
            case IN -> column + " IN (" + bindAll((List<?>) value) + Chars.RIGHT_PAREN;
            case NOT_IN -> column + " NOT IN (" + bindAll((List<?>) value) + Chars.RIGHT_PAREN;
            case IS_EMPTY -> type == FilterScalarType.TEXT
                ? Chars.LEFT_PAREN + column + " IS NULL OR " + column + " = '')"
                : column + " IS NULL";
            case IS_NOT_EMPTY -> type == FilterScalarType.TEXT
                ? Chars.LEFT_PAREN + column + " IS NOT NULL AND " + column + " <> '')"
                : column + " IS NOT NULL";
            case IS_NULL -> column + " IS NULL";
            case IS_NOT_NULL -> column + " IS NOT NULL";
        };
    }

    /**
     * 编译 LIKE 或 NOT LIKE，并带上转义符
     *
     * @param column  已经确定的列引用
     * @param negated 是否取反
     * @param pattern 已转义的匹配文本
     * @return {@link String} LIKE 条件 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String like(String column, boolean negated, String pattern) {
        String keyword = negated ? " NOT LIKE " : " LIKE ";
        return column + keyword + bind(pattern) + " ESCAPE '\\'";
    }

    /**
     * 编译区间条件
     *
     * @param column  已经确定的列引用
     * @param negated 是否取反
     * @param range   已转成服务端类型的区间
     * @return {@link String} 区间条件 SQL
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private String compileBetween(String column, boolean negated, TableFilterValueParser.RangeValue range) {
        String keyword = negated ? " NOT BETWEEN " : " BETWEEN ";
        return column + keyword + bind(range.start()) + " AND " + bind(range.end());
    }

    /**
     * 读取生效上限，仅在未提供实现时使用默认值，提供者异常不做回退
     *
     * @param provider 可选的上限提供者
     * @return {@link TableFilterLimits} 当前上限
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    static TableFilterLimits currentLimits(ObjectProvider<TableFilterLimitProvider> provider) {
        TableFilterLimitProvider available = provider.getIfAvailable();
        return available == null ? TableFilterLimits.defaults() : available.currentLimits();
    }

    /**
     * 记录不包含 SQL、列名和值的结构化拒绝日志
     *
     * @param tableKey 页面标识
     * @param fieldKey 字段标识
     * @param reason   拒绝原因代码
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    static void logRejection(String tableKey, String fieldKey, String reason) {
        log.warn("高级筛选查询被拒绝 userId={} tenantId={} contextType={} tableKey={} fieldKey={} reason={}",
            UserContextHolder.userId(), UserContextHolder.tenantId(), UserContextHolder.workspaceType(), tableKey, fieldKey, reason);
    }

    /**
     * 创建带节点路径的业务异常
     *
     * @param messageKey 错误消息键
     * @param path       当前节点路径
     * @param args       消息参数
     * @return {@link BizException} 业务异常
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    static BizException invalid(@PropertyKey(resourceBundle = "i18n.messages") String messageKey,
                                String path, Object... args) {
        Object[] messageArgs = new Object[args.length + 1];
        messageArgs[0] = path;
        System.arraycopy(args, 0, messageArgs, 1, args.length);
        return BizException.i18n(messageKey, messageArgs);
    }
}
