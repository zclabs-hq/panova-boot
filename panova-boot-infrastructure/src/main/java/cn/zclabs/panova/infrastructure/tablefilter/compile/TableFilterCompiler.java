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
import cn.zclabs.panova.common.constants.CustomFieldConstants;
import cn.zclabs.panova.common.core.FilterPageQuery;
import cn.zclabs.panova.common.exception.BizException;
import cn.zclabs.panova.common.filter.FilterExpression;
import cn.zclabs.panova.common.filter.TableSort;
import cn.zclabs.panova.infrastructure.tablefilter.FilterFieldPlaceholder;
import cn.zclabs.panova.infrastructure.tablefilter.FilterScalarType;
import cn.zclabs.panova.infrastructure.tablefilter.TableFilterSql;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableDefinition;
import cn.zclabs.panova.infrastructure.tablefilter.registry.FilterableTableRegistry;
import lombok.RequiredArgsConstructor;
import org.apache.commons.lang3.ObjectUtils;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.BeanWrapper;
import org.springframework.beans.PropertyAccessorFactory;
import org.springframework.beans.factory.ObjectProvider;

import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static cn.zclabs.panova.infrastructure.tablefilter.compile.FilterExpressionCompilation.*;

/**
 * 按服务端字段目录和配置编译筛选与排序参数，打开会话时校验工作区和页面权限
 * 物理列由 SQL 执行前的拦截器匹配
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-06-13
 */
@RequiredArgsConstructor
public class TableFilterCompiler {

    /**
     * 默认排序使用的创建时间属性
     */
    private static final String DEFAULT_SORT_PROPERTY = "createdAt";

    /**
     * 稳定排序补上的主键属性
     */
    private static final String KEY_PROPERTY = "id";

    /**
     * 自定义字段筛选键前缀
     */
    public static final String CUSTOM_FIELD_PREFIX = "ext.";

    /**
     * 业务表存放自定义扩展字段 JSONB 的逻辑属性名，对应物理列 ext_fields
     */
    private static final String CUSTOM_FIELDS_PROPERTY = "extFields";

    /**
     * 表格筛选注册表
     */
    private final FilterableTableRegistry tableFilterRegistry;

    /**
     * 字段占位符在执行时绑定实际 SQL 列，编译阶段不依赖 Mapper 别名
     */
    private final FilterFieldPlaceholder fieldPlaceholder;

    /**
     * 可选的编译上限提供者，无实现时使用代码默认值
     */
    private final ObjectProvider<TableFilterLimitProvider> limitProvider;

    /**
     * 当前能用来编译的字段
     */
    private final FilterFieldConfigProvider runtimeFieldProvider;

    /**
     * 校验表格工作区和页面权限后创建编译会话，不检查具体请求的必填参数
     *
     * @param tableKey 表格标识
     * @return {@link Session} 本次请求的编译会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public Session openSession(String tableKey) {
        tableFilterRegistry.requireAccessible(tableKey);
        return new RequestCompilation(tableKey);
    }

    /**
     * 初始化时沿用已校验的表格及字段索引，不再通过提供者读取同一份配置
     *
     * @param table  已完成访问校验的表格
     * @param fields 当前用户可用于校验个人视图的字段
     * @return {@link Session} 本次初始化的视图校验会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-12-20
     */
    public Session openViewSession(FilterableTableDefinition table, Map<String, EffectiveFilterField> fields) {
        RequestCompilation session = new RequestCompilation(table.tableKey());
        session.runtimeFields = fields;
        return session;
    }

    /**
     * 根据实际 QueryDTO 类型读取表格身份，并检查必备查询条件
     *
     * @param query 分页查询
     * @return {@link Session} 本次请求的编译会话
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public Session openSession(FilterPageQuery query) {
        FilterableTableDefinition metadata = tableFilterRegistry.requireAccessibleByQueryType(query.getClass());
        RequestCompilation compilation = new RequestCompilation(metadata.tableKey());
        compilation.assertRequiredQuery(query);
        return compilation;
    }

    /**
     * 同时编译筛选与排序
     *
     * @param query 分页查询
     * @return {@link TableFilterSql} Mapper 参数
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public TableFilterSql compile(FilterPageQuery query) {
        FilterableTableDefinition metadata = tableFilterRegistry.requireAccessibleByQueryType(query.getClass());
        return new RequestCompilation(metadata.tableKey()).compile(query);
    }

    /**
     * 一次请求的编译会话
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    public interface Session {
        /**
         * 返回已校验的表格身份
         *
         * @return {@link String} 表格标识
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        String tableKey();

        /**
         * 判断当前表格运行时字段目录是否包含指定字段键，复用本会话已加载的字段映射
         *
         * @param fieldKey 字段键
         * @return {@code boolean} 存在时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        boolean hasField(String fieldKey);

        /**
         * 编译筛选和排序
         *
         * @param query 分页请求
         * @return {@link TableFilterSql} Mapper 参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        TableFilterSql compile(FilterPageQuery query);

        /**
         * 编译筛选表达式
         *
         * @param filter 筛选表达式
         * @return {@link TableFilterSql} Mapper 参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        TableFilterSql compileFilter(FilterExpression.Group filter);

        /**
         * 校验待保存视图的字段、操作符和值，不要求此时填齐必备查询条件
         * QUERY 规则仅允许在根 AND 下出现一次，校验通过后不生成查询参数赋值
         *
         * @param filter 个人视图表达式
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        void validatePersistedFilter(FilterExpression.Group filter);

        /**
         * 编译排序，未提供配置时使用创建时间与主键倒序
         * 自定义排序未包含主键时追加主键倒序，提交数量上限不包含该追加项
         *
         * @param sorting 排序配置
         * @return {@link TableFilterSql} Mapper 参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        TableFilterSql compileSorting(List<TableSort> sorting);
    }

    /**
     * 一次请求使用的编译会话
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private final class RequestCompilation implements Session {

        /**
         * 页面标识
         */
        private final String tableKey;

        /**
         * 首次使用后固定的运行时字段
         */
        private Map<String, EffectiveFilterField> runtimeFields;

        /**
         * 创建按表格配置加载运行时字段的编译会话
         *
         * @param tableKey 已完成访问校验的表格身份
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private RequestCompilation(String tableKey) {
            this.tableKey = tableKey;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        public String tableKey() {
            return tableKey;
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-20
         */
        @Override
        public boolean hasField(String fieldKey) {
            return fieldKey != null && fields().containsKey(fieldKey);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        public TableFilterSql compile(FilterPageQuery query) {
            assertRequiredQuery(query);
            TableFilterSql filter = compileFilter(query.getFilter());
            TableFilterSql sorting = compileSorting(query.getSorting());
            return TableFilterSql.compiled(tableKey, filter.getWhere(), filter.getParams(), sorting.getOrderBy());
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        public TableFilterSql compileFilter(FilterExpression.Group filter) {
            return compileFilter(filter, false);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        public void validatePersistedFilter(FilterExpression.Group filter) {
            compileFilter(filter, true);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        public TableFilterSql compileSorting(List<TableSort> sorting) {
            if (ObjectUtils.isEmpty(sorting)) {
                return TableFilterSql.compiled(tableKey, Chars.EMPTY, Map.of(), defaultSorting());
            }
            TableFilterLimits limits = currentLimits(limitProvider);
            if (sorting.size() > limits.maxSorts()) {
                throw BizException.i18n("table.filter.sort.max", limits.maxSorts());
            }
            List<SortClause> clauses = sorting.stream()
                .map(this::toSortClause)
                .toList();
            Stream<String> stableSort = clauses.stream().anyMatch(SortClause::keyProperty)
                ? Stream.empty()
                : Stream.of(fieldPlaceholder.field(KEY_PROPERTY) + " DESC");
            List<String> sql = Stream.concat(clauses.stream().map(SortClause::sql), stableSort).toList();
            return TableFilterSql.compiled(tableKey, Chars.EMPTY, Map.of(), String.join(Chars.COMMA_SPACE, sql));
        }

        /**
         * 使用本次请求固定下来的页面和字段配置，编译筛选表达式
         *
         * @param filter             筛选表达式
         * @param persistQueryParams 保存视图时允许查询参数字段留在表达式里
         * @return {@link TableFilterSql} 筛选 SQL 和绑定参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private TableFilterSql compileFilter(FilterExpression.Group filter, boolean persistQueryParams) {
            if (!persistQueryParams) {
                assertRequiredFilter(filter);
            }
            if (filter == null) {
                return TableFilterSql.empty(tableKey);
            }
            PageCompilation compilation = new PageCompilation(tableKey, fields(), persistQueryParams);
            String condition = compilation.compileRoot(filter);
            if (ObjectUtils.isEmpty(filter.getChildren())) {
                return TableFilterSql.empty(tableKey);
            }
            return TableFilterSql.compiled(tableKey, "AND (" + condition + Chars.RIGHT_PAREN,
                compilation.params, Chars.EMPTY);
        }

        /**
         * 必备筛选必须是根 AND 的直接非空规则，OR 分支不能绕过
         *
         * @param filter 待提交的表达式
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private void assertRequiredFilter(FilterExpression.Group filter) {
            for (EffectiveFilterField field : requiredFields(false)) {
                if (!hasRootRule(filter, field.spec().fieldKey())) {
                    throw requiredMissing("filter", field, "required-query-missing");
                }
            }
        }

        /**
         * 查询参数和筛选表达式分开检查，参数缺失不能退化成不带条件的查询
         *
         * @param query 分页查询参数
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private void assertRequiredQuery(FilterPageQuery query) {
            assertRequiredFilter(query.getFilter());
            BeanWrapper properties = PropertyAccessorFactory.forBeanPropertyAccess(query);
            for (EffectiveFilterField field : requiredFields(true)) {
                if (isMissingQueryValue(queryProperty(properties, field.spec().property()))) {
                    throw requiredMissing("query", field, "required-query-parameter-missing");
                }
            }
        }

        /**
         * 按提供者返回映射的遍历顺序取出必备字段，调用方报告第一处缺失
         *
         * @param queryParam {@code true} 只取查询参数，{@code false} 只取筛选表达式字段
         * @return {@link List} 必备字段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private List<EffectiveFilterField> requiredFields(boolean queryParam) {
            return fields().values().stream()
                .filter(field -> field.queryRequired() && field.isQueryParam() == queryParam)
                .toList();
        }

        /**
         * 判断必备筛选是否已作为根 AND 的直接非空规则出现，OR 分支不能绕过
         * <p>
         * 数字 {@code 0} 和 {@code false} 视为已填写
         *
         * @param filter   待提交的根分组
         * @param fieldKey 字段标识
         * @return {@code boolean} 根 AND 下是否已有该字段的非空规则
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private static boolean hasRootRule(FilterExpression.Group filter, String fieldKey) {
            if (filter == null) {
                return false;
            }
            if (filter.getLogic() != FilterExpression.Logic.AND) {
                return false;
            }
            if (filter.getChildren() == null) {
                return false;
            }
            return filter.getChildren().stream().anyMatch(node -> isFilledRule(node, fieldKey));
        }

        /**
         * 判断节点是否为指定字段的非空规则
         * <p>
         * 数字 {@code 0} 和 {@code false} 视为已填写
         *
         * @param node     表达式节点
         * @param fieldKey 字段标识
         * @return {@code boolean} 是该字段且值非空时返回 {@code true}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private static boolean isFilledRule(FilterExpression node, String fieldKey) {
            if (!(node instanceof FilterExpression.Rule rule)) {
                return false;
            }
            if (!fieldKey.equals(rule.getFieldKey()) || rule.getOperator() == null) {
                return false;
            }
            return !TableFilterValueParser.isVacantValue(rule.getValue(), rule.getOperator());
        }

        /**
         * 记录拒绝原因，并返回必备查询条件缺失异常
         *
         * @param path   节点路径，筛选表达式为 {@code filter}，查询参数为 {@code query}
         * @param field  缺失的必备字段
         * @param reason 日志中的拒绝原因
         * @return {@link BizException} 业务异常，消息键为 {@code table.filter.required-query.missing}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private BizException requiredMissing(String path, EffectiveFilterField field, String reason) {
            logRejection(tableKey, field.spec().fieldKey(), reason);
            return invalid("table.filter.required-query.missing", path, field.spec().fieldName());
        }

        /**
         * 读取查询对象上的属性，属性名缺失或不可读时视为没有值
         *
         * @param properties 查询对象的属性访问器
         * @param property   字段对应的 Java 属性
         * @return {@link Object} 属性值，不可读时为 {@code null}
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private static Object queryProperty(BeanWrapper properties, String property) {
            if (property == null || !properties.isReadableProperty(property)) {
                return null;
            }
            return properties.getPropertyValue(property);
        }

        /**
         * 空白、多值空项均不能满足必备参数；数字零和 false 是有效值
         *
         * @param value 请求参数值
         * @return {@code boolean} 是否缺少有效值
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private static boolean isMissingQueryValue(Object value) {
            if (ObjectUtils.isEmpty(value) || value instanceof CharSequence text && StringUtils.isBlank(text)) {
                return true;
            }
            return value instanceof Collection<?> values && values.stream().anyMatch(RequestCompilation::isMissingQueryValue);
        }

        /**
         * 校验一条排序，并转成 ORDER BY 片段
         *
         * @param item 排序项
         * @return {@link SortClause} 排序片段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private SortClause toSortClause(TableSort item) {
            if (item == null || StringUtils.isBlank(item.fieldKey()) || item.direction() == null) {
                throw BizException.i18n("table.filter.sort.field-direction.required");
            }
            requireSortable(item.fieldKey());
            String direction = item.direction() == TableSort.Direction.DESC ? " DESC" : " ASC";
            return new SortClause(fieldPlaceholder.field(item.fieldKey()) + direction,
                KEY_PROPERTY.equals(item.fieldKey()));
        }

        /**
         * 使用创建时间和主键字段生成稳定倒序，物理列在 SQL 执行前绑定
         *
         * @return {@link String} 默认排序片段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private String defaultSorting() {
            return fieldPlaceholder.field(DEFAULT_SORT_PROPERTY) + " DESC, "
                + fieldPlaceholder.field(KEY_PROPERTY) + " DESC";
        }

        /**
         * 从当前开放清单核对排序能力，不在此阶段解析物理列
         *
         * @param fieldKey 字段标识
         * @return {@link EffectiveFilterField} 可排序字段
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private EffectiveFilterField requireSortable(String fieldKey) {
            EffectiveFilterField field = fields().get(fieldKey);
            if (field == null || field.isQueryParam() || !field.spec().sortable()) {
                logRejection(tableKey, fieldKey, "sort-field-unavailable");
                throw BizException.i18n("table.filter.sort.field.not-open");
            }
            return field;
        }

        /**
         * 首次访问时向提供者读取字段映射，后续复用同一引用，不再加载或复制
         *
         * @return {@link Map} 运行时字段映射
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private Map<String, EffectiveFilterField> fields() {
            if (runtimeFields == null) {
                runtimeFields = runtimeFieldProvider.listFields(tableKey);
            }
            return runtimeFields;
        }
    }

    /**
     * 把页面筛选编译成字段占位符和 {@code #{filterSql.params.pN}}
     *
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private final class PageCompilation extends FilterExpressionCompilation {

        /**
         * 按参数名保存的查询参数
         */
        private final Map<String, Object> params = new LinkedHashMap<>();

        /**
         * 创建一次页面筛选编译
         *
         * @param tableKey           表格标识
         * @param fields             本次可编译的字段
         * @param persistQueryParams 保存视图时允许查询参数字段留在表达式里
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        private PageCompilation(String tableKey, Map<String, EffectiveFilterField> fields, boolean persistQueryParams) {
            super(tableKey, fields, currentLimits(limitProvider), persistQueryParams);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        protected String bind(Object value) {
            String key = "p" + params.size();
            params.put(key, value);
            return "#{filterSql.params.%s}".formatted(key);
        }

        /**
         * {@inheritDoc}
         *
         * @author payne.zhuang
         * @since 1.0.0 - 2026-06-13
         */
        @Override
        protected String column(String fieldKey, String path) {
            return fieldPlaceholder.field(fieldKey);
        }

        /**
         * 自定义字段键以 {@link #CUSTOM_FIELD_PREFIX} 开头时，校验白名单正则并编译为参数化 PostgreSQL JSONB 提取表达式
         *
         * @param fieldKey 字段标识
         * @param type     字段标量类型
         * @param path     当前节点路径
         * @return {@link String} 列占位符或 JSONB 提取与类型转换表达式
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        @Override
        protected String column(String fieldKey, FilterScalarType type, String path) {
            if (!fieldKey.startsWith(CUSTOM_FIELD_PREFIX)) {
                return column(fieldKey, path);
            }
            String jsonKey = fieldKey.substring(CUSTOM_FIELD_PREFIX.length());
            if (!CustomFieldConstants.FIELD_KEY_PATTERN.matcher(jsonKey).matches()) {
                logRejection(tableKey, fieldKey, "custom-field-key-invalid");
                throw invalid("table.filter.rule.field.not-open", path);
            }
            return switch (type) {
                case INTEGER, LONG, DECIMAL -> guardedCast(jsonKey, "numeric");
                case DATE -> guardedCast(jsonKey, "date");
                case BOOLEAN -> guardedCast(jsonKey, "boolean");
                default -> extractCustomFieldText(jsonKey);
            };
        }

        /**
         * 生成带 PostgreSQL {@code pg_input_is_valid} 保护的类型转换表达式，格式不匹配的历史值按 {@code NULL} 参与筛选，避免整次查询失败
         *
         * @param jsonKey 自定义字段 JSON 键名
         * @param pgType  目标 PostgreSQL 类型名（如 {@code numeric}、{@code date}、{@code boolean}）
         * @return {@link String} 受格式保护的 SQL 列转换表达式
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        private String guardedCast(String jsonKey, String pgType) {
            String textExpr = extractCustomFieldText(jsonKey);
            return "(CASE WHEN pg_input_is_valid(" + textExpr
                + ", '" + pgType + "') THEN " + textExpr + "::" + pgType + " END)";
        }

        /**
         * 生成提取自定义字段 JSON 文本值的 SQL 表达式
         *
         * @param jsonKey 自定义字段 JSON 键名
         * @return {@link String} JSON 文本提取 SQL 表达式
         * @author payne.zhuang
         * @since 1.0.0 - 2026-12-05
         */
        private String extractCustomFieldText(String jsonKey) {
            return Chars.LEFT_PAREN + fieldPlaceholder.field(CUSTOM_FIELDS_PROPERTY)
                + " ->> " + bind(jsonKey) + Chars.RIGHT_PAREN;
        }
    }

    /**
     * 一条排序对应的 ORDER BY 片段
     *
     * @param sql         排序 SQL
     * @param keyProperty 是否为主键属性
     * @author payne.zhuang
     * @since 1.0.0 - 2026-06-13
     */
    private record SortClause(String sql, boolean keyProperty) {
    }
}
